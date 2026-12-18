import test from "node:test";
import assert from "node:assert/strict";
import { createAppServer } from "../server.js";

const configuredEnv = {
  GROQ_API_KEY: "test-secret",
  GROQ_MODEL: "openai/gpt-oss-20b"
};

async function withServer(options, run) {
  const server = createAppServer(options);
  await new Promise(resolve => server.listen(0, "127.0.0.1", resolve));
  const address = server.address();
  try {
    await run(`http://127.0.0.1:${address.port}`);
  } finally {
    await new Promise((resolve, reject) => server.close(error => error ? reject(error) : resolve()));
  }
}

test("health endpoint responds without a Groq secret", async () => {
  await withServer({ env: {} }, async base => {
    const response = await fetch(base + "/health");
    assert.equal(response.status, 200);
    assert.deepEqual(await response.json(), { ok: true, service: "pageforge-ai" });
  });
});

test("unknown routes return 404", async () => {
  await withServer({ env: configuredEnv }, async base => {
    const response = await fetch(base + "/missing");
    assert.equal(response.status, 404);
  });
});

test("chat rejects missing configuration", async () => {
  await withServer({ env: {} }, async base => {
    const response = await fetch(base + "/v1/chat", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ question: "q", documentText: "text" })
    });
    assert.equal(response.status, 503);
  });
});

test("chat validates question and document", async () => {
  await withServer({ env: configuredEnv }, async base => {
    const response = await fetch(base + "/v1/chat", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ question: "", documentText: "text" })
    });
    assert.equal(response.status, 400);
  });
});

test("chat forwards document context to Groq and returns its answer", async () => {
  let sent;
  const fetchImpl = async (url, options) => {
    assert.equal(url, "https://api.groq.com/openai/v1/chat/completions");
    assert.equal(options.headers.authorization, "Bearer test-secret");
    sent = JSON.parse(options.body);
    return new Response(JSON.stringify({
      choices: [{ message: { content: "A grounded answer [Page 1]." } }]
    }), { status: 200, headers: { "content-type": "application/json" } });
  };

  await withServer({ env: configuredEnv, fetchImpl }, async base => {
    const response = await fetch(base + "/v1/chat", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        question: "What is stated?",
        documentText: "[Page 1] Source text."
      })
    });
    assert.equal(response.status, 200);
    assert.equal((await response.json()).answer, "A grounded answer [Page 1].");
    assert.match(sent.messages[1].content, /\[Page 1\] Source text\./);
  });
});

test("preflight includes CORS headers", async () => {
  await withServer({ env: configuredEnv }, async base => {
    const response = await fetch(base + "/v1/chat", { method: "OPTIONS" });
    assert.equal(response.status, 204);
    assert.equal(response.headers.get("access-control-allow-origin"), "*");
  });
});

test("per-IP rate limit blocks the ninth request in a minute", async () => {
  await withServer({ env: configuredEnv, fetchImpl: async () => {
    throw new Error("Groq should not be called for an invalid request");
  } }, async base => {
    const send = spoof => fetch(base + "/v1/chat", {
      method: "POST",
      headers: {
        "content-type": "application/json",
        "x-forwarded-for": spoof + ", stable-client"
      },
      body: JSON.stringify({ question: "", documentText: "text" })
    });
    for (let i = 0; i < 8; i++) assert.equal((await send("changing-spoof-" + i)).status, 400);
    assert.equal((await send("another-spoof")).status, 429);
  });
});
