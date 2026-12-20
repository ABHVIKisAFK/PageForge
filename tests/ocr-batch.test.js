import test from "node:test";
import assert from "node:assert/strict";
import handler from "../api/v1/ocr/batch.js";
import { geminiVisionOcrBatch } from "../lib/ai.js";

function response() {
  return {
    statusCode: 0,
    headers: {},
    body: "",
    status(code) { this.statusCode = code; return this; },
    setHeader(key, value) { this.headers[key] = value; },
    send(value) { this.body = value; return value; }
  };
}

test("batch OCR endpoint rejects methods other than POST", async () => {
  const res = response();
  await handler({ method: "GET", headers: {}, socket: {} }, res);
  assert.equal(res.statusCode, 405);
  assert.equal(res.headers.allow, "POST");
});

test("batch OCR endpoint rejects requests without exactly two pages", async () => {
  const res = response();
  await handler({
    method: "POST",
    headers: { "x-forwarded-for": "192.0.2.201" },
    socket: {},
    body: { images: [] }
  }, res);
  assert.equal(res.statusCode, 400);
  assert.match(JSON.parse(res.body).error, /exactly two/i);
});

test("batch OCR endpoint rejects oversized combined page payloads", async () => {
  const res = response();
  await handler({
    method: "POST",
    headers: { "x-forwarded-for": "192.0.2.202" },
    socket: {},
    body: { images: [{ image: "a".repeat(1_900_000) }, { image: "b".repeat(1_900_001) }] }
  }, res);
  assert.equal(res.statusCode, 413);
});

test("batch OCR validates page image MIME data before contacting Gemini", async () => {
  await assert.rejects(
    geminiVisionOcrBatch({ images: [
      { image: "not-an-image", mimeType: "image/jpeg" },
      { image: "not-an-image", mimeType: "image/jpeg" }
    ] }),
    /invalid or exceeds/
  );
});
