import test from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

const endpoint = "https://arazo.example/v1/chat/completions";
const accountId = "a".repeat(32);

function makeEnv(overrides = {}) {
  return {
    ARAZO_ACCESS_SECRET: "a".repeat(32),
    CLOUDFLARE_API_TOKEN: "cloudflare-test-token",
    CLOUDFLARE_ACCOUNT_ID: accountId,
    CLOUDFLARE_MODEL: "@cf/test-configured-model",
    ARAZO_RATE_LIMITER: { limit: async () => ({ success: true }) },
    ...overrides
  };
}

function makeRequest(body, options = {}) {
  const headers = new Headers({
    Authorization: "Bearer " + "a".repeat(32),
    "Content-Type": "application/json",
    "CF-Connecting-IP": "203.0.113.8"
  });
  for (const [key, value] of Object.entries(options.headers || {})) headers.set(key, value);
  return new Request(options.url || endpoint, {
    method: options.method || "POST",
    headers,
    body
  });
}

async function withFetch(mock, action) {
  const original = globalThis.fetch;
  globalThis.fetch = mock;
  try { return await action(); } finally { globalThis.fetch = original; }
}

test("rejects unknown paths", async () => {
  const response = await worker.fetch(makeRequest("{}", { url: "https://arazo.example/not-found" }), makeEnv());
  assert.equal(response.status, 404);
});

test("rejects an API secret shorter than 32 characters", async () => {
  const response = await worker.fetch(
    makeRequest(JSON.stringify({ messages: [{ role: "user", content: "Hi" }] })),
    makeEnv({ ARAZO_ACCESS_SECRET: "too-short" })
  );
  assert.equal(response.status, 503);
});

test("rejects invalid server configuration", async () => {
  const response = await worker.fetch(
    makeRequest(JSON.stringify({ messages: [{ role: "user", content: "Hi" }] })),
    makeEnv({ CLOUDFLARE_ACCOUNT_ID: "not-an-account-id" })
  );
  assert.equal(response.status, 503);
});

test("rejects an invalid bearer token before rate limiting", async () => {
  let calls = 0;
  const response = await worker.fetch(
    makeRequest("{}", { headers: { Authorization: "Bearer wrong" } }),
    makeEnv({ ARAZO_RATE_LIMITER: { limit: async () => { calls += 1; return { success: true }; } } })
  );
  assert.equal(response.status, 401);
  assert.equal(calls, 0);
});

test("fails closed when the rate-limit binding is missing", async () => {
  const response = await worker.fetch(
    makeRequest(JSON.stringify({ messages: [{ role: "user", content: "Hi" }] })),
    makeEnv({ ARAZO_RATE_LIMITER: undefined })
  );
  assert.equal(response.status, 503);
});

test("rejects requests over the configured rate limit", async () => {
  let key = "";
  const response = await worker.fetch(
    makeRequest(JSON.stringify({ messages: [{ role: "user", content: "Hi" }] })),
    makeEnv({ ARAZO_RATE_LIMITER: { limit: async ({ key: value }) => { key = value; return { success: false }; } } })
  );
  assert.equal(response.status, 429);
  assert.equal(response.headers.get("Retry-After"), "60");
  assert.equal(key, "a".repeat(32));
});

test("rejects request bodies over 1 MiB", async () => {
  const body = JSON.stringify({ messages: [{ role: "user", content: "x".repeat(1024 * 1024) }] });
  const response = await worker.fetch(makeRequest(body), makeEnv());
  assert.equal(response.status, 413);
});

test("rejects unsupported roles and more than twenty messages", async () => {
  const unsupported = await worker.fetch(
    makeRequest(JSON.stringify({ messages: [{ role: "tool", content: "Hi" }] })),
    makeEnv()
  );
  assert.equal(unsupported.status, 400);
  const many = Array.from({ length: 21 }, () => ({ role: "user", content: "Hi" }));
  const tooMany = await worker.fetch(makeRequest(JSON.stringify({ messages: many })), makeEnv());
  assert.equal(tooMany.status, 400);
});

test("requires JSON content type", async () => {
  const response = await worker.fetch(
    makeRequest("{}", { headers: { "Content-Type": "text/plain" } }),
    makeEnv()
  );
  assert.equal(response.status, 415);
});

test("uses the configured Worker model and returns no-store upstream response", async () => {
  const messages = [{ role: "user", content: "سلام" }];
  let forwarded;
  const response = await withFetch(async (url, init) => {
    forwarded = { url: String(url), body: JSON.parse(init.body), authorization: init.headers.Authorization };
    return new Response(JSON.stringify({ choices: [] }), {
      status: 200,
      headers: { "Content-Type": "application/json" }
    });
  }, () => worker.fetch(makeRequest(JSON.stringify({ model: "untrusted-client-model", messages })), makeEnv()));

  assert.equal(response.status, 200);
  assert.equal(response.headers.get("Cache-Control"), "no-store");
  assert.equal(forwarded.body.model, "@cf/test-configured-model");
  assert.deepEqual(forwarded.body.messages, messages);
  assert.equal(forwarded.body.stream, false);
  assert.equal(forwarded.authorization, "Bearer cloudflare-test-token");
  assert.ok(forwarded.url.includes(accountId));
});

test("rejects upstream responses larger than 4 MiB", async () => {
  const response = await withFetch(
    async () => new Response("x".repeat(4 * 1024 * 1024 + 1), {
      status: 200,
      headers: { "Content-Type": "text/plain" }
    }),
    () => worker.fetch(
      makeRequest(JSON.stringify({ messages: [{ role: "user", content: "Hi" }] })),
      makeEnv()
    )
  );
  assert.equal(response.status, 502);
  const body = await response.json();
  assert.match(body.error.message, /4 MiB/);
});

test("maps upstream connection failures to 502", async () => {
  const response = await withFetch(
    async () => { throw new Error("network unavailable"); },
    () => worker.fetch(makeRequest(JSON.stringify({ messages: [{ role: "user", content: "Hi" }] })), makeEnv())
  );
  assert.equal(response.status, 502);
});
