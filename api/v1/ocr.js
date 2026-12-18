import { allowRequest, groqCompletion, sendJson } from "../../lib/ai.js";

export const config = {
  api: { bodyParser: { sizeLimit: "4mb" } }
};

export default async function handler(req, res) {
  if (req.method !== "POST") {
    res.setHeader("allow", "POST");
    return sendJson(res, 405, { error: "Use POST for OCR." });
  }
  if (!allowRequest(req)) {
    return sendJson(res, 429, { error: "Too many requests. Wait a minute and try again." });
  }

  const image = typeof req.body?.image === "string" ? req.body.image : "";
  const mimeType = typeof req.body?.mimeType === "string" ? req.body.mimeType : "image/jpeg";
  const match = image.match(/^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/);
  if (!match || match[1] !== mimeType || image.length > 3_700_000) {
    return sendJson(res, 400, { error: "Send one JPEG, PNG or WebP page image under 2.7 MB." });
  }

  try {
    const text = await groqCompletion({
      model: process.env.OCR_MODEL || "qwen/qwen3.8-27b",
      temperature: 0.1,
      maxTokens: 3500,
      messages: [
        {
          role: "system",
          content: "You are a high-accuracy OCR engine. Transcribe all visible text from the supplied document page exactly. Prioritise handwritten notes, cursive writing, textbook pages, equations, headings and tables. Preserve paragraph order, line breaks, bullets, symbols and page structure. Do not summarise, explain, correct spelling, or invent unreadable words. Mark genuinely unreadable short spans as [unclear]. Return only the transcription."
        },
        {
          role: "user",
          content: [
            { type: "text", text: "Transcribe this complete page. Include handwritten and printed content." },
            { type: "image_url", image_url: { url: image } }
          ]
        }
      ]
    });
    return sendJson(res, 200, { text, model: process.env.OCR_MODEL || "qwen/qwen3.8-27b" });
  } catch (error) {
    return sendJson(res, error.status || 502, { error: error.message || "OCR request failed." });
  }
}
