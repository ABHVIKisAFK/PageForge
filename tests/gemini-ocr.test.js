import test from "node:test";
import assert from "node:assert/strict";
import { geminiVisionOcr } from "../lib/ai.js";

test("Gemini visual OCR uses the current default model and server-side API-key header", async () => {
  const previousKey = process.env.GEMINI_API_KEY;
  const previousModel = process.env.GEMINI_OCR_MODEL;
  const previousFetch = globalThis.fetch;
  process.env.GEMINI_API_KEY = "test-gemini-key";
  delete process.env.GEMINI_OCR_MODEL;
  let request;
  globalThis.fetch = async (url, options) => {
    request = { url: String(url), options };
    return {
      ok: true,
      status: 200,
      async json() {
        return { candidates: [{ content: { parts: [{ text: "## Page 1\n\nQuestion 1: Solve." }] } }] };
      }
    };
  };
  try {
    const text = await geminiVisionOcr({
      image: "data:image/jpeg;base64,aGVsbG8=",
      mimeType: "image/jpeg"
    });
    assert.equal(text, "## Page 1\n\nQuestion 1: Solve.");
    assert.match(request.url, /gemini-3\.8-flash:generateContent$/);
    assert.equal(request.options.headers["x-goog-api-key"], "test-gemini-key");
    assert.equal(request.url.includes("key="), false);
    const body = JSON.parse(request.options.body);
    assert.ok(body.systemInstruction.parts[0].text.includes("handwritten"));
    assert.equal(body.contents[0].parts[1].inline_data.mime_type, "image/jpeg");
    assert.equal(body.generationConfig.maxOutputTokens, 8192);
  } finally {
    globalThis.fetch = previousFetch;
    if (previousKey === undefined) delete process.env.GEMINI_API_KEY;
    else process.env.GEMINI_API_KEY = previousKey;
    if (previousModel === undefined) delete process.env.GEMINI_OCR_MODEL;
    else process.env.GEMINI_OCR_MODEL = previousModel;
  }
});
