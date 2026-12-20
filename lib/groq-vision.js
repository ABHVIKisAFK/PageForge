const OCR_TIMEOUT_MS = 45_000;

export async function groqVisionOcr({ image, mimeType = "image/jpeg" }) {
  const key = process.env.GROK_API_KEY || process.env.GROQ_API_KEY;
  if (!key) {
    const error = new Error("OCR fallback is not configured on the PageForge server.");
    error.status = 503;
    throw error;
  }

  const match = /^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/.exec(image || "");
  if (!match || match[1] !== mimeType) {
    const error = new Error("OCR fallback received an invalid image.");
    error.status = 400;
    throw error;
  }

  const instructions = [
    "You are PageForge's high-accuracy visual OCR and document transcription engine.",
    "Transcribe the page exactly. Do not summarize, answer questions, explain, or rewrite it.",
    "Read every visible printed and handwritten word, including cursive notes, marginal notes, labels, captions, footnotes, headers and page numbers.",
    "Preserve the original reading order and visual structure. Detect headings, paragraphs, columns, numbered questions, multiple-choice options, lists and tables.",
    "For mathematics, preserve fractions, exponents, roots, Greek letters, operators, subscripts, superscripts, units and equations faithfully. Never solve the equations.",
    "Keep diagram labels and handwritten annotations near the related content in the transcription.",
    "Do not autocorrect spelling, normalize wording, invent missing text, merge unrelated lines or silently omit small text.",
    "If a short span is genuinely unreadable, mark only that span as [unclear].",
    "Return only a clean Markdown transcription, with no introduction or conclusion."
  ].join(" ");

  let response;
  try {
    response = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        authorization: `Bearer ${key}`,
        "content-type": "application/json"
      },
      signal: AbortSignal.timeout(OCR_TIMEOUT_MS),
      body: JSON.stringify({
        model: process.env.GROK_OCR_MODEL || "qwen/qwen3.8-27b",
        messages: [{
          role: "user",
          content: [
            { type: "text", text: instructions + " Read this entire page from top to bottom. Include all printed text, handwriting, equations, answer choices, table cells and diagram labels. Keep the source wording exact." },
            { type: "image_url", image_url: { url: image } }
          ]
        }],
        temperature: 0.1,
        max_tokens: 8192
      })
    });
  } catch (cause) {
    const error = new Error(cause?.name === "TimeoutError" || cause?.name === "AbortError"
      ? "Backup OCR request timed out."
      : "Could not reach the backup OCR service.");
    error.status = 502;
    throw error;
  }

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const detail = payload?.error?.message;
    const error = new Error(response.status === 429
      ? "Backup OCR rate limit reached. Try again shortly."
      : "Backup OCR returned an error" + (detail ? ": " + detail : "."));
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }

  const text = payload?.choices?.[0]?.message?.content;
  if (typeof text !== "string" || !text.trim()) {
    const error = new Error("Backup OCR returned an empty result.");
    error.status = 502;
    throw error;
  }
  return text.trim();
}
