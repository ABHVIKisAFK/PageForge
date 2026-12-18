import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const env = { GROQ_API_KEY: "test-secret", GROQ_MODEL: "openai/gpt-oss-20b", GROQ_VISION_MODEL: "qwen/qwen3.8-27b" };

test("health endpoint responds without a Groq secret", async () => {
  const response = await worker.fetch(new Request("https://worker.test/health"), {});
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { ok: true, service: "pageforge-ai", aiConfigured: false, visionConfigured: false });
});

test("vision OCR rejects missing configuration", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/ocr", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({ imageData: "data:image/jpeg;base64,AA==" })
  }), {});
  assert.equal(response.status, 503);
});

test("vision OCR validates image payload", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/ocr", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({ imageData: "not-an-image" })
  }), env);
  assert.equal(response.status, 400);
});

test("vision OCR forwards a page image to the configured Groq vision model", async () => {
  const originalFetch = globalThis.fetch;
  let sent;
  globalThis.fetch = async (url, options) => {
    assert.equal(url, "https://api.groq.com/openai/v1/chat/completions");
    sent = JSON.parse(options.body);
    return new Response(JSON.stringify({ choices: [{ message: { content: "Handwritten page transcription." } }] }), {
      status: 200, headers: { "content-type": "application/json" }
    });
  };
  try {
    const response = await worker.fetch(new Request("https://worker.test/v1/ocr", {
      method: "POST", headers: { "content-type": "application/json" },
      body: JSON.stringify({ imageData: "data:image/jpeg;base64,AA==", pageNumber: 2 })
    }), env);
    assert.equal(response.status, 200);
    assert.equal((await response.json()).text, "Handwritten page transcription.");
    assert.equal(sent.model, "qwen/qwen3.8-27b");
    assert.equal(sent.messages[1].content[1].image_url.url, "data:image/jpeg;base64,AA==");
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("unknown routes return 404", async () => {
  const response = await worker.fetch(new Request("https://worker.test/nope"), env);
  assert.equal(response.status, 404);
});

test("chat rejects missing configuration", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/chat", {
    method: "POST", body: JSON.stringify({ question: "q", documentText: "text" })
  }), {});
  assert.equal(response.status, 503);
});

test("chat validates question and document", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/chat", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({ question: "", documentText: "text" })
  }), env);
  assert.equal(response.status, 400);
});

test("chat forwards document context to Groq and returns its answer", async () => {
  const originalFetch = globalThis.fetch;
  let sent;
  globalThis.fetch = async (url, options) => {
    assert.equal(url, "https://api.groq.com/openai/v1/chat/completions");
    sent = JSON.parse(options.body);
    return new Response(JSON.stringify({ choices: [{ message: { content: "A grounded answer [Page 1]." } }] }), {
      status: 200, headers: { "content-type": "application/json" }
    });
  };
  try {
    const response = await worker.fetch(new Request("https://worker.test/v1/chat", {
      method: "POST", headers: { "content-type": "application/json" },
      body: JSON.stringify({ question: "What is stated?", documentText: "[Page 1] Source text." })
    }), env);
    assert.equal(response.status, 200);
    assert.equal((await response.json()).answer, "A grounded answer [Page 1].");
    assert.match(sent.messages[1].content, /\[Page 1\] Source text\./);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("preflight includes CORS headers", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/chat", { method: "OPTIONS" }), env);
  assert.equal(response.status, 204);
  assert.equal(response.headers.get("access-control-allow-origin"), "*");
});
