import { sendJson } from "../lib/ai.js";

export default function handler(req, res) {
  if (req.method !== "GET") {
    res.setHeader("allow", "GET");
    return sendJson(res, 405, { error: "Use GET for the health check." });
  }
  const geminiConfigured = Boolean(process.env.GEMINI_API_KEY);
  const groqConfigured = Boolean(process.env.GROK_API_KEY || process.env.GROQ_API_KEY);
  return sendJson(res, 200, {
    ok: true,
    service: "pageforge-ai",
    configured: geminiConfigured || groqConfigured,
    providers: { gemini: geminiConfigured, groq: groqConfigured },
    ocr: {
      provider: "gemini",
      model: process.env.GEMINI_OCR_MODEL || "gemini-3.5-flash-lite",
      configured: geminiConfigured
    }
  });
}
