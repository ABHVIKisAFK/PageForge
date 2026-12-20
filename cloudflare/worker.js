const MAX_IMAGE_BYTES = 1_000_000;
const MAX_REQUESTS_PER_MINUTE = 10;
const RATE_WINDOWS = new Map();

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      ...extraHeaders
    }
  });
}

// Best-effort per-isolate protection. Configure a Cloudflare Rate Limiting
// binding for stronger enforcement before making this worker public.
function allowRequest(request) {
  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  const now = Date.now();
  const current = RATE_WINDOWS.get(ip);
  if (!current || now - current.started >= 60_000) {
    RATE_WINDOWS.set(ip, { started: now, count: 1 });
    return true;
  }
  if (current.count >= MAX_REQUESTS_PER_MINUTE) return false;
  current.count += 1;
  return true;
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "Access-Control-Allow-Origin": "*",
          "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
          "Access-Control-Allow-Headers": "Content-Type"
        }
      });
    }

    if (request.method === "GET") {
      return json({ ok: true, service: "PageForge OCR", engine: 3 });
    }

    if (request.method !== "POST") {
      return json({ success: false, error: "Method not allowed" }, 405);
    }

    if (!allowRequest(request)) {
      return json({
        success: false,
        error: "Backup OCR request limit reached. Wait before sending more pages.",
        code: "RATE_LIMIT"
      }, 429, { "Retry-After": "60" });
    }

    if (!env.OCR_SPACE_API_KEY) {
      return json({
        success: false,
        error: "OCR service is not configured",
        code: "MISSING_API_KEY"
      }, 500);
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ success: false, error: "Invalid JSON request" }, 400);
    }

    const image = body?.image;
    if (typeof image !== "string") {
      return json({ success: false, error: "Missing image" }, 400);
    }

    const match = image.match(/^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/]+={0,2})$/);
    if (!match) {
      return json({ success: false, error: "Unsupported or invalid image format" }, 400);
    }

    const base64 = match[2];
    const padding = base64.endsWith("==") ? 2 : base64.endsWith("=") ? 1 : 0;
    const imageBytes = Math.floor(base64.length * 3 / 4) - padding;
    if (imageBytes > MAX_IMAGE_BYTES) {
      return json({
        success: false,
        error: "Image exceeds OCR.space's 1 MB limit",
        code: "IMAGE_TOO_LARGE"
      }, 413);
    }

    try {
      const form = new FormData();
      form.append("base64Image", image);
      form.append("OCREngine", "3");
      form.append("language", "auto");
      form.append("isTable", "true");
      form.append("isOverlayRequired", "false");

      const response = await fetch("https://api.ocr.space/parse/image", {
        method: "POST",
        headers: { "apikey": env.OCR_SPACE_API_KEY },
        body: form,
        signal: AbortSignal.timeout(30_000)
      });
      const result = await response.json();

      if (!response.ok) {
        return json({
          success: false,
          error: response.status === 429
            ? "Backup OCR provider quota reached"
            : "Backup OCR provider request failed",
          code: response.status === 429 ? "OCR_QUOTA_LIMIT" : "OCR_PROVIDER_ERROR"
        }, response.status === 429 ? 429 : 502);
      }

      if (result.IsErroredOnProcessing) {
        return json({
          success: false,
          error: "Backup OCR could not process this page",
          code: "OCR_PROCESSING_ERROR"
        }, 422);
      }

      const text = (result.ParsedResults || [])
        .map(item => item.ParsedText || "")
        .filter(Boolean)
        .join("\n\n");
      if (!text.trim()) {
        return json({ success: false, error: "No readable text found", code: "NO_TEXT" }, 422);
      }

      return json({ success: true, text, provider: "ocr.space", engine: 3 });
    } catch {
      return json({
        success: false,
        error: "Backup OCR service could not be reached",
        code: "OCR_CONNECTION_ERROR"
      }, 502);
    }
  }
};
