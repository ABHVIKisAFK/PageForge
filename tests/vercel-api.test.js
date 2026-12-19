import test from "node:test";
import assert from "node:assert/strict";
import { allowRequest, sendJson } from "../lib/ai.js";
import chatHandler from "../api/v1/chat.js";

test("rate limiter allows a normal request", () => {
  const req = { headers: { "x-forwarded-for": "192.0.2.10" }, socket: {} };
  assert.equal(allowRequest(req, 1000), true);
});

test("rate limiter blocks requests after the per-minute limit", () => {
  const req = { headers: { "x-forwarded-for": "192.0.2.11" }, socket: {} };
  let allowed = true;
  for (let i = 0; i < 18; i++) allowed = allowRequest(req, 2000);
  assert.equal(allowed, true);
  assert.equal(allowRequest(req, 2000), false);
});

test("rate limiter resets after its time window", () => {
  const req = { headers: { "x-forwarded-for": "192.0.2.12" }, socket: {} };
  for (let i = 0; i < 18; i++) allowRequest(req, 3000);
  assert.equal(allowRequest(req, 63_001), true);
});

test("sendJson returns a JSON response with no-store headers", () => {
  const headers = {};
  const res = {
    statusCode: 0,
    body: "",
    status(code) { this.statusCode = code; return this; },
    setHeader(key, value) { headers[key] = value; },
    send(value) { this.body = value; return value; }
  };
  sendJson(res, 201, { ok: true });
  assert.equal(res.statusCode, 201);
  assert.deepEqual(JSON.parse(res.body), { ok: true });
  assert.equal(headers["cache-control"], "no-store");
});


test("Ask AI uses Gemini first when GEMINI_API_KEY is configured", async () => {
  const previousKey = process.env.GEMINI_API_KEY;
  const previousModel = process.env.GEMINI_CHAT_MODEL;
  const previousFetch = globalThis.fetch;
  process.env.GEMINI_API_KEY = "test-gemini-key";
  process.env.GEMINI_CHAT_MODEL = "gemini-2.5-flash";
  let requestedUrl = "";
  let requestedBody = null;
  globalThis.fetch = async (url, options) => {
    requestedUrl = String(url);
    requestedBody = JSON.parse(options.body);
    return {
      ok: true,
      status: 200,
      async json() {
        return { candidates: [{ content: { parts: [{ text: "Answer from Gemini." }] } }] };
      }
    };
  };

  const headers = {};
  const res = {
    statusCode: 0,
    body: "",
    status(code) { this.statusCode = code; return this; },
    setHeader(key, value) { headers[key] = value; },
    send(value) { this.body = value; return value; }
  };
  try {
    await chatHandler({
      method: "POST",
      headers: { "x-forwarded-for": "192.0.2.240" },
      socket: {},
      body: { question: "What is the main idea?", documentText: "[Page 1] Sample document text." }
    }, res);

    const payload = JSON.parse(res.body);
    assert.equal(res.statusCode, 200);
    assert.equal(payload.provider, "gemini");
    assert.equal(payload.answer, "Answer from Gemini.");
    assert.match(requestedUrl, /generativelanguage\.googleapis\.com/);
    assert.equal(requestedBody.contents[0].role, "user");
    assert.match(requestedBody.contents[0].parts[0].text, /Sample document text/);
  } finally {
    globalThis.fetch = previousFetch;
    if (previousKey === undefined) delete process.env.GEMINI_API_KEY;
    else process.env.GEMINI_API_KEY = previousKey;
    if (previousModel === undefined) delete process.env.GEMINI_CHAT_MODEL;
    else process.env.GEMINI_CHAT_MODEL = previousModel;
  }
});


test("OCR has a separate rate-limit bucket sized for multi-page documents", () => {
  const req = { headers: { "x-forwarded-for": "192.0.2.77" }, socket: {} };
  for (let i = 0; i < 18; i++) assert.equal(allowRequest(req, 9000, 60, "ocr"), true);
  assert.equal(allowRequest(req, 9000), true);
  for (let i = 18; i < 60; i++) assert.equal(allowRequest(req, 9000, 60, "ocr"), true);
  assert.equal(allowRequest(req, 9000, 60, "ocr"), false);
});
