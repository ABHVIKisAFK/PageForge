const WINDOWS = new Map();
const WINDOW_MS = 60_000;
const MAX_REQUESTS = 18;
const AI_TIMEOUT_MS = 12_000;
const OCR_TIMEOUT_MS = 45_000;

export function sendJson(res, status, payload) {
  res.status(status);
  res.setHeader("content-type", "application/json; charset=utf-8");
  res.setHeader("cache-control", "no-store");
  res.setHeader("x-content-type-options", "nosniff");
  return res.send(JSON.stringify(payload));
}

export function allowRequest(req, now = Date.now(), maxRequests = MAX_REQUESTS, bucket = "default") {
  const forwarded = req.headers["x-forwarded-for"];
  const ip = (Array.isArray(forwarded) ? forwarded[0] : forwarded || req.socket?.remoteAddress || "unknown")
    .split(",")[0].trim();
  const key = bucket + ":" + ip;
  const current = WINDOWS.get(key);
  if (!current || now - current.started >= WINDOW_MS) {
    WINDOWS.set(key, { started: now, count: 1 });
    return true;
  }
  if (current.count >= maxRequests) return false;
  current.count += 1;
  return true;
}

export async function groqCompletion({ model, messages, temperature = 0.2, maxTokens = 1200, timeoutMs = AI_TIMEOUT_MS }) {
  // GROK_API_KEY is the preferred project secret name. Keep GROQ_API_KEY
  // as a backwards-compatible fallback for existing deployments.
  const key = process.env.GROK_API_KEY || process.env.GROQ_API_KEY;
  if (!key) {
    const error = new Error("AI service is not configured. Add GROK_API_KEY to the Vercel project environment.");
    error.status = 503;
    throw error;
  }

  let response;
  try {
    response = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        authorization: `Bearer ${key}`,
        "content-type": "application/json"
      },
      signal: AbortSignal.timeout(timeoutMs),
      body: JSON.stringify({
        model,
        messages,
        temperature,
        max_tokens: maxTokens
      })
    });
  } catch (cause) {
    const error = new Error(cause?.name === "TimeoutError" || cause?.name === "AbortError"
      ? "Groq OCR request timed out."
      : "Could not reach the AI service. Check the connection and try again.");
    error.status = 502;
    throw error;
  }

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(response.status === 429
      ? "Groq is busy or the account rate limit was reached. Try again shortly."
      : "Groq returned an error. Check the model and API key configuration.");
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }

  const text = payload?.choices?.[0]?.message?.content;
  if (typeof text !== "string" || !text.trim()) {
    const error = new Error("Groq returned an empty response.");
    error.status = 502;
    throw error;
  }
  return text.trim();
}

export async function geminiCompletion({ messages, temperature = 0.2, maxTokens = 1200, timeoutMs = AI_TIMEOUT_MS }) {
  const key = process.env.GEMINI_API_KEY;
  if (!key) {
    const error = new Error("Gemini AI is not configured. Add GEMINI_API_KEY to the Vercel project environment.");
    error.status = 503;
    throw error;
  }

  const systemText = messages.filter(message => message.role === "system")
    .map(message => String(message.content || "")).join("\n\n");
  const contents = messages.filter(message => message.role !== "system").map(message => ({
    role: message.role === "assistant" ? "model" : "user",
    parts: [{ text: String(message.content || "") }]
  })).filter(message => message.parts[0].text.trim());

  if (!contents.length) {
    const error = new Error("Gemini received an empty conversation.");
    error.status = 400;
    throw error;
  }

  let response;
  try {
    response = await fetch("https://generativelanguage.googleapis.com/v1beta/models/" +
      encodeURIComponent(process.env.GEMINI_CHAT_MODEL || "gemini-2.5-flash") +
      ":generateContent?key=" + encodeURIComponent(key), {
      method: "POST",
      headers: { "content-type": "application/json" },
      signal: AbortSignal.timeout(timeoutMs),
      body: JSON.stringify({
        ...(systemText ? { systemInstruction: { parts: [{ text: systemText }] } } : {}),
        contents,
        generationConfig: { temperature, maxOutputTokens: maxTokens }
      })
    });
  } catch (cause) {
    const error = new Error(cause?.name === "TimeoutError" || cause?.name === "AbortError"
      ? "Gemini AI request timed out."
      : "Could not reach Gemini AI. Check the connection and try again.");
    error.status = 502;
    throw error;
  }

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const detail = payload?.error?.message;
    const error = new Error(response.status === 429
      ? "Gemini rate limit reached. Try again shortly."
      : "Gemini AI returned an error" + (detail ? ": " + detail : ". Check the API key and model configuration."));
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }

  const text = payload?.candidates?.[0]?.content?.parts?.map(part => part.text || "").join("").trim();
  if (!text) {
    const reason = payload?.candidates?.[0]?.finishReason;
    const error = new Error("Gemini returned no answer" + (reason ? " (finish reason: " + reason + ")." : "."));
    error.status = 502;
    throw error;
  }
  return text;
}

export async function geminiVisionOcr({ image, mimeType = "image/jpeg" }) {
  const key = process.env.GEMINI_API_KEY;
  if (!key) {
    const error = new Error("Gemini OCR is not configured. Add GEMINI_API_KEY to the Vercel project environment.");
    error.status = 503;
    throw error;
  }
  const match = /^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/.exec(image || "");
  if (!match || match[1] !== mimeType) {
    const error = new Error("Gemini OCR received an invalid image.");
    error.status = 400;
    throw error;
  }
  const model = process.env.GEMINI_OCR_MODEL || "gemini-3.5-flash-lite";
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
    response = await fetch("https://generativelanguage.googleapis.com/v1beta/models/" +
      encodeURIComponent(model) + ":generateContent", {
      method: "POST",
      headers: {
        "content-type": "application/json",
        "x-goog-api-key": key
      },
      signal: AbortSignal.timeout(OCR_TIMEOUT_MS),
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: instructions }] },
        contents: [{
          role: "user",
          parts: [
            { text: "Read this entire page from top to bottom. Include all printed text, handwriting, equations, answer choices, table cells and diagram labels. Keep the source wording exact." },
            { inline_data: { mime_type: mimeType, data: match[2] } }
          ]
        }],
        generationConfig: { temperature: 0.1, maxOutputTokens: 8192 }
      })
    });
  } catch (cause) {
    const error = new Error(cause?.name === "TimeoutError" || cause?.name === "AbortError"
      ? "Gemini OCR request timed out."
      : "Could not reach Gemini OCR.");
    error.status = 502;
    throw error;
  }
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const detail = payload?.error?.message;
    const error = new Error(response.status === 429
      ? "Gemini Flash-Lite quota or rate limit reached. Check the project's active limits in Google AI Studio."
      : "Gemini OCR returned an error" + (detail ? ": " + detail : ". Check the API key and model configuration."));
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }
  const text = payload?.candidates?.[0]?.content?.parts?.map(part => part.text || "").join("").trim();
  if (!text) {
    const error = new Error("Gemini returned an empty OCR result.");
    error.status = 502;
    throw error;
  }
  return text;
}


export async function ocrSpaceVisionOcr({ image, mimeType = "image/jpeg" }) {
  const key = process.env.OCR_SPACE_API_KEY;
  if (!key) {
    const error = new Error("OCR.space fallback is not configured. Add OCR_SPACE_API_KEY to the server environment.");
    error.status = 503;
    throw error;
  }

  const match = /^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/.exec(image || "");
  if (!match || match[1] !== mimeType) {
    const error = new Error("OCR.space received an invalid page image.");
    error.status = 400;
    throw error;
  }

  const imageBytes = Math.floor(match[2].length * 3 / 4);
  if (imageBytes > 1_000_000) {
    const error = new Error("This page is too large for the free OCR.space fallback (1 MB per image). Gemini failed, and PageForge did not reduce image quality automatically. Try a lower-resolution scan or a smaller page image.");
    error.status = 413;
    throw error;
  }

  const form = new URLSearchParams();
  form.set("base64Image", image);
  form.set("language", "auto");
  form.set("OCREngine", "3");
  form.set("isTable", "true");
  form.set("isOverlayRequired", "false");

  let response;
  try {
    response = await fetch("https://api.ocr.space/parse/image", {
      method: "POST",
      headers: {
        apikey: key,
        "content-type": "application/x-www-form-urlencoded"
      },
      body: form.toString(),
      signal: AbortSignal.timeout(OCR_TIMEOUT_MS)
    });
  } catch (cause) {
    const error = new Error(cause?.name === "TimeoutError" || cause?.name === "AbortError"
      ? "OCR.space Engine 3 timed out."
      : "Could not reach the OCR.space service.");
    error.status = 502;
    throw error;
  }

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error("OCR.space returned an HTTP " + response.status + " error.");
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }

  const parsed = Array.isArray(payload?.ParsedResults) ? payload.ParsedResults : [];
  const text = parsed.map(item => typeof item?.ParsedText === "string" ? item.ParsedText.trim() : "")
    .filter(Boolean).join("\n\n");
  if (payload?.IsErroredOnProcessing || !text) {
    const detail = Array.isArray(payload?.ErrorMessage) ? payload.ErrorMessage.join("; ") : payload?.ErrorMessage;
    const pageError = parsed.map(item => item?.ErrorMessage || item?.ErrorDetails).filter(Boolean).join("; ");
    const error = new Error("OCR.space could not read this page" + (detail || pageError ? ": " + (detail || pageError) : "."));
    error.status = 502;
    throw error;
  }

  return text;
}
