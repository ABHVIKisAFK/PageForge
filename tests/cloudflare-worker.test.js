import test from "node:test";
import assert from "node:assert/strict";
import worker from "../cloudflare/worker.js";

test("Cloudflare worker health check identifies primary and backup OCR routes", async () => {
  const response = await worker.fetch(new Request("https://worker.test/"), {});
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.ok, true);
  assert.equal(body.service, "PageForge");
  assert.ok(body.routes.includes("/api/health"));
  assert.ok(body.routes.includes("/api/v1/chat"));
  assert.ok(body.routes.includes("/api/v1/ocr"));
  assert.ok(body.routes.includes("/api/v1/ocr/batch"));
  assert.ok(body.routes.includes("/backup"));
});

test("Cloudflare batch endpoint rejects anything other than two pages", async () => {
  const request = new Request("https://worker.test/api/v1/ocr/batch", {
    method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "192.0.2.11" },
    body: JSON.stringify({ images: [] })
  });
  const response = await worker.fetch(request, {});
  assert.equal(response.status, 400);
  assert.match((await response.json()).error, /exactly two/i);
});

test("Cloudflare single-page endpoint rejects malformed image data", async () => {
  const request = new Request("https://worker.test/api/v1/ocr", {
    method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "192.0.2.12" },
    body: JSON.stringify({ image: "not-an-image", mimeType: "image/jpeg" })
  });
  const response = await worker.fetch(request, {});
  assert.equal(response.status, 400);
});

test("Cloudflare backup endpoint rejects malformed image data", async () => {
  const request = new Request("https://worker.test/backup", {
    method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "192.0.2.13" },
    body: JSON.stringify({ image: "not-an-image" })
  });
  const response = await worker.fetch(request, {});
  assert.equal(response.status, 400);
});


test("Cloudflare AI Reader rejects missing question and document text", async () => {
  const request = new Request("https://worker.test/api/v1/chat", {
    method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "192.0.2.14" },
    body: JSON.stringify({ question: "", documentText: "" })
  });
  const response = await worker.fetch(request, {});
  assert.equal(response.status, 400);
  assert.match((await response.json()).error, /question/i);
});
