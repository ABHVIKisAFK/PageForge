import test from "node:test";
import assert from "node:assert/strict";
import { allowRequest, ocrSpaceVisionOcr, sendJson } from "../lib/ai.js";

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

test("OCR request bucket can be capped at twelve requests per minute", () => {
  const req = { headers: { "x-forwarded-for": "192.0.2.13" }, socket: {} };
  let allowed = true;
  for (let i = 0; i < 12; i++) allowed = allowRequest(req, 4000, 12, "ocr");
  assert.equal(allowed, true);
  assert.equal(allowRequest(req, 4000, 12, "ocr"), false);
});


test("OCR.space Engine 3 sends a page image and returns parsed text", async () => {
  const oldKey = process.env.OCR_SPACE_API_KEY;
  const oldFetch = global.fetch;
  process.env.OCR_SPACE_API_KEY = "test-key";
  global.fetch = async (url, options) => {
    assert.equal(url, "https://api.ocr.space/parse/image");
    assert.equal(options.headers.apikey, "test-key");
    assert.equal(options.body.get("OCREngine"), "3");
    assert.equal(options.body.get("language"), "auto");
    assert.equal(options.body.get("isTable"), "true");
    return new Response(JSON.stringify({
      IsErroredOnProcessing: false,
      ParsedResults: [{ ParsedText: "Recognised page text" }]
    }), { status: 200, headers: { "content-type": "application/json" } });
  };
  try {
    const image = "data:image/jpeg;base64," + Buffer.from("test-image").toString("base64");
    assert.equal(await ocrSpaceVisionOcr({ image, mimeType: "image/jpeg" }), "Recognised page text");
  } finally {
    global.fetch = oldFetch;
    if (oldKey === undefined) delete process.env.OCR_SPACE_API_KEY;
    else process.env.OCR_SPACE_API_KEY = oldKey;
  }
});

test("OCR.space free-tier image size limit is enforced before upload", async () => {
  const oldKey = process.env.OCR_SPACE_API_KEY;
  const oldFetch = global.fetch;
  process.env.OCR_SPACE_API_KEY = "test-key";
  let called = false;
  global.fetch = async () => { called = true; throw new Error("should not upload oversized image"); };
  try {
    const image = "data:image/jpeg;base64," + Buffer.alloc(1_000_001).toString("base64");
    await assert.rejects(
      ocrSpaceVisionOcr({ image, mimeType: "image/jpeg" }),
      /1 MB per image/
    );
    assert.equal(called, false);
  } finally {
    global.fetch = oldFetch;
    if (oldKey === undefined) delete process.env.OCR_SPACE_API_KEY;
    else process.env.OCR_SPACE_API_KEY = oldKey;
  }
});
