import { allowRequest, geminiVisionOcr, groqCompletion, sendJson } from "../../lib/ai.js";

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
  if (!allowRequest(req, Date.now(), 60, "ocr")) {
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
    if (process.env.GEMINI_API_KEY) {
      try {
        const text = await geminiVisionOcr({ image, mimeType });
        return sendJson(res, 200, { text, model: process.env.GEMINI_OCR_MODEL || "gemini-3.8-flash", provider: "gemini" });
      } catch (geminiError) {
        try {
          const text = await groqCompletion({
            model: process.env.OCR_MODEL || "qwen/qwen3.8-27b",
            timeoutMs: 45_000,
            temperature: 0.1,
            maxTokens: 3500,
            messages: [
              { role: "system", content: "You are a document OCR and layout reconstruction engine. Transcribe the complete page exactly and return clean Markdown, not a plain-text blob. Detect headings, paragraphs, columns, numbered and bulleted lists, tables, equations, captions, footnotes and handwritten annotations. Preserve normal reading order and keep handwriting in its visual position. Use Markdown headings, lists and tables only when supported by the page layout. Preserve spelling, punctuation and symbols. Do not summarise, rewrite, autocorrect or invent text. Mark genuinely unreadable spans as [unclear]." },
              { role: "user", content: [
                { type: "text", text: "Read the whole page, including handwriting and printed text. Reconstruct its visible structure in Markdown while keeping every word faithful to the source." },
                { type: "image_url", image_url: { url: image } }
              ] }
            ]
          });
          return sendJson(res, 200, { text, model: process.env.OCR_MODEL || "qwen/qwen3.8-27b", provider: "groq", fallback: "groq" });
        } catch (groqError) {
          const error = new Error("Gemini OCR and Groq fallback both failed: " +
            (geminiError.message || "Gemini unavailable.") + " " +
            (groqError.message || "Groq unavailable."));
          error.status = geminiError.status === 429 || groqError.status === 429 ? 429 : 502;
          throw error;
        }
      }
    }
    const text = await groqCompletion({
      model: process.env.OCR_MODEL || "qwen/qwen3.8-27b",
      timeoutMs: 45_000,
      temperature: 0.1,
      maxTokens: 3500,
      messages: [
        { role: "system", content: "You are a document OCR and layout reconstruction engine. Transcribe the entire page exactly and return clean Markdown. Identify headings, paragraphs, columns, numbered and bulleted lists, tables, equations, captions, footnotes and handwritten annotations. Preserve the page's reading order and keep handwriting in its visual position. Use Markdown headings, lists and tables only when the page supports them. Preserve spelling, punctuation and symbols. Do not summarise, rewrite, autocorrect or invent text. Mark genuinely unreadable spans as [unclear]." },
        { role: "user", content: [
          { type: "text", text: "Read the whole page, including handwriting and printed text. Reconstruct its visible structure in Markdown without omitting or changing words." },
          { type: "image_url", image_url: { url: image } }
        ] }
      ]
    });
    return sendJson(res, 200, { text, model: process.env.OCR_MODEL || "qwen/qwen3.8-27b", provider: "groq" });
  } catch (error) {
    if (error.status === 429) res.setHeader("retry-after", "60");
    return sendJson(res, error.status || 502, { error: error.message || "OCR request failed." });
  }
}
