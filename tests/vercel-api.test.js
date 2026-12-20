import test from "node:test";
import assert from "node:assert/strict";
import { allowRequest, sendJson } from "../lib/ai.js";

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
