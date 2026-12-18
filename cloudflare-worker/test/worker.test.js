import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const env = { GROQ_API_KEY: "test-secret", GROQ_MODEL: "openai/gpt-oss-20b" };

test("health endpoint responds without a Groq secret", async () => {
  const response = await worker.fetch(new Request("https://worker.test/health"), {});
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { ok: true, service: "pageforge-ai" });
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


test("AI OCR validates page image input", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/ocr", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({ image: "not-an-image", mimeType: "image/jpeg" })
  }), env);
  assert.equal(response.status, 400);
});

test("AI OCR sends the page image to the configured vision model", async () => {
  const originalFetch = globalThis.fetch;
  let sent;
  globalThis.fetch = async (url, options) => {
    assert.equal(url, "https://api.groq.com/openai/v1/chat/completions");
    sent = JSON.parse(options.body);
    return new Response(JSON.stringify({ choices: [{ message: { content: "Handwritten heading\\nPrinted textbook text." } }] }), {
      status: 200, headers: { "content-type": "application/json" }
    });
  };
  try {
    const image = "data:image/jpeg;base64,dGVzdA==";
    const response = await worker.fetch(new Request("https://worker.test/v1/ocr", {
      method: "POST", headers: { "content-type": "application/json" },
      body: JSON.stringify({ image, mimeType: "image/jpeg" })
    }), { ...env, OCR_MODEL: "meta-llama/llama-4-scout-17b-16e-instruct" });
    assert.equal(response.status, 200);
    assert.match((await response.json()).text, /Handwritten heading/);
    assert.equal(sent.model, "meta-llama/llama-4-scout-17b-16e-instruct");
    assert.equal(sent.messages[1].content[1].image_url.url, image);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("preflight includes CORS headers", async () => {
  const response = await worker.fetch(new Request("https://worker.test/v1/chat", { method: "OPTIONS" }), env);
  assert.equal(response.status, 204);
  assert.equal(response.headers.get("access-control-allow-origin"), "*");
});
