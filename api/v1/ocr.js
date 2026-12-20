import { allowRequest, geminiVisionOcr, sendJson } from "../../lib/ai.js";

export const config = {
  api: { bodyParser: { sizeLimit: "4mb" } },
  maxDuration: 60
};

export default async function handler(req, res) {
  if (req.method !== "POST") {
    res.setHeader("allow", "POST");
    return sendJson(res, 405, { error: "Use POST for OCR." });
  }
  // The Android app sends one page per request. Keep OCR separate from chat
  // and allow a complete multi-page document to be processed in one run.
  if (!allowRequest(req, Date.now(), 10, "ocr")) {
    res.setHeader("retry-after", "60");
    return sendJson(res, 429, { error: "OCR request limit reached. PageForge will retry after the limit resets." });
  }

  const image = typeof req.body?.image === "string" ? req.body.image : "";
  const mimeType = typeof req.body?.mimeType === "string" ? req.body.mimeType : "image/jpeg";
  const match = image.match(/^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/);
  if (!match || match[1] !== mimeType || image.length > 3_700_000) {
    return sendJson(res, 400, { error: "Send one JPEG, PNG or WebP page image under 2.7 MB." });
  }

  try {
    if (!process.env.GEMINI_API_KEY) {
      return sendJson(res, 503, { error: "Gemini OCR is not configured on the PageForge server." });
    }
    const model = process.env.GEMINI_OCR_MODEL || "gemini-3.5-flash-lite";
    const text = await geminiVisionOcr({ image, mimeType });
    return sendJson(res, 200, { text, model, provider: "gemini" });
  } catch (error) {
    if (error.retryAfter) res.setHeader("retry-after", String(error.retryAfter));
    else if (error.status === 429 || error.status === 503) res.setHeader("retry-after", "30");
    return sendJson(res, error.status || 502, { error: error.message || "OCR request failed." });
  }
}
