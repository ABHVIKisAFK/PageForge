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
  // Android sends one page per request. Keep the established page pipeline intact.
  if (!allowRequest(req, Date.now(), 12, "ocr")) {
    res.setHeader("retry-after", "60");
    return sendJson(res, 429, { error: "OCR request limit reached. PageForge will retry after the limit resets." });
  }

  const image = typeof req.body?.image === "string" ? req.body.image : "";
  const mimeType = typeof req.body?.mimeType === "string" ? req.body.mimeType : "image/jpeg";
  const match = image.match(/^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/);
  if (!match || match[1] !== mimeType || image.length > 3_700_000) {
    return sendJson(res, 400, { error: "Send one JPEG, PNG or WebP page image under 2.7 MB." });
  }

  if (!process.env.GEMINI_API_KEY) {
    return sendJson(res, 503, { error: "Gemini OCR is not configured on the PageForge server." });
  }

  try {
    const text = await geminiVisionOcr({ image, mimeType });
    return sendJson(res, 200, {
      text,
      model: process.env.GEMINI_OCR_MODEL || "gemini-3.5-flash-lite",
      provider: "gemini"
    });
  } catch (error) {
    const message = String(error?.message || "");
    // A project/account permission denial is permanent for this request.
    // Preserve 403 so Android does not waste retries on a non-transient error.
    const permissionDenied = /permission denied|access_denied|permission_denied/i.test(message);
    const status = permissionDenied ? 403 : (error.status || 502);
    if (status === 429) res.setHeader("retry-after", "60");
    return sendJson(res, status, { error: message || "OCR request failed." });
  }
}
