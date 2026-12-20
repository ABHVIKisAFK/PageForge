import { allowRequest, geminiVisionOcrBatch, sendJson } from "../../../lib/ai.js";

export const config = {
  api: { bodyParser: { sizeLimit: "4mb" } },
  maxDuration: 60
};

export default async function handler(req, res) {
  if (req.method !== "POST") {
    res.setHeader("allow", "POST");
    return sendJson(res, 405, { error: "Use POST for OCR batches." });
  }
  // A two-page request counts as one OCR request, while sharing the same
  // per-IP limit as single-page OCR. This does not increase provider RPM.
  if (!allowRequest(req, Date.now(), 10, "ocr")) {
    res.setHeader("retry-after", "60");
    return sendJson(res, 429, { error: "OCR request limit reached. PageForge will retry after the limit resets." });
  }

  const images = req.body?.images;
  if (!Array.isArray(images) || images.length !== 2) {
    return sendJson(res, 400, { error: "Send exactly two page images in an OCR batch." });
  }
  const totalLength = images.reduce((sum, item) =>
    sum + (typeof item?.image === "string" ? item.image.length : 0), 0);
  if (totalLength > 3_650_000) {
    return sendJson(res, 413, { error: "The two-page batch is too large. PageForge will use single-page OCR instead." });
  }

  try {
    if (!process.env.GEMINI_API_KEY) {
      return sendJson(res, 503, { error: "Gemini OCR is not configured on the PageForge server." });
    }
    const pages = await geminiVisionOcrBatch({ images });
    return sendJson(res, 200, {
      pages,
      model: process.env.GEMINI_OCR_MODEL || "gemini-3.5-flash-lite",
      provider: "gemini",
      batchSize: 2
    });
  } catch (error) {
    if (error.retryAfter) res.setHeader("retry-after", String(error.retryAfter));
    else if (error.status === 429) res.setHeader("retry-after", "60");
    return sendJson(res, error.status || 502, { error: error.message || "Batch OCR request failed." });
  }
}
