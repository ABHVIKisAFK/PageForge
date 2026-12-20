import { allowRequest, geminiVisionOcr, sendJson } from "../../lib/ai.js";
import { groqVisionOcr } from "../../lib/groq-vision.js";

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

  try {
    if (!process.env.GEMINI_API_KEY && !(process.env.GROK_API_KEY || process.env.GROQ_API_KEY)) {
      return sendJson(res, 503, { error: "No cloud OCR provider is configured on the PageForge server." });
    }

    const geminiModel = process.env.GEMINI_OCR_MODEL || "gemini-3.5-flash-lite";
    let text;
    let provider = "gemini";
    let model = geminiModel;

    if (!process.env.GEMINI_API_KEY) {
      text = await groqVisionOcr({ image, mimeType });
      provider = "groq";
      model = process.env.GROK_OCR_MODEL || "qwen/qwen3.8-27b";
    } else {
      try {
        text = await geminiVisionOcr({ image, mimeType });
      } catch (geminiError) {
        // Google can deny an otherwise valid key at the project/account level.
        // Only that service-level permission failure triggers the vision backup.
        const denied = /permission denied on the service|access_denied|permission_denied/i
          .test(String(geminiError?.message || ""));
        if (!denied || !(process.env.GROK_API_KEY || process.env.GROQ_API_KEY)) {
          throw geminiError;
        }
        text = await groqVisionOcr({ image, mimeType });
        provider = "groq";
        model = process.env.GROK_OCR_MODEL || "qwen/qwen3.8-27b";
      }
    }

    return sendJson(res, 200, { text, model, provider });
  } catch (error) {
    if (error.status === 429) res.setHeader("retry-after", "60");
    return sendJson(res, error.status || 502, { error: error.message || "OCR request failed." });
  }
}
