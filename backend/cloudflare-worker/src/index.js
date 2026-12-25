const MAX_REQUEST_BYTES = 1024 * 1024;
const MAX_MESSAGE_BYTES = 256 * 1024;
const MAX_MESSAGES = 20;
const MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
const UPSTREAM_TIMEOUT_MS = 45_000;
const DEFAULT_MODEL = "@cf/meta/llama-3.1-8b-instruct";
const UPSTREAM_BASE = "https://api.cloudflare.com/client/v4/accounts/";

function jsonError(message, status, extraHeaders = {}) {
  return Response.json({ error: { message } }, {
    status,
    headers: { "Cache-Control": "no-store", ...extraHeaders }
  });
}

function constantTimeEqual(left, right) {
  if (typeof left !== "string" || typeof right !== "string") return false;
  const length = Math.max(left.length, right.length);
  let difference = left.length ^ right.length;
  for (let index = 0; index < length; index += 1) {
    difference |= (left.charCodeAt(index) || 0) ^ (right.charCodeAt(index) || 0);
  }
  return difference === 0;
}

class RequestBodyError extends Error {
  constructor(message, status) {
    super(message);
    this.status = status;
  }
}

class UpstreamResponseTooLargeError extends Error {}

async function readBoundedJson(request) {
  const declaredLength = request.headers.get("Content-Length");
  if (declaredLength !== null) {
    if (!/^\d+$/.test(declaredLength)) throw new RequestBodyError("Invalid Content-Length header.", 400);
    const length = Number(declaredLength);
    if (!Number.isSafeInteger(length)) throw new RequestBodyError("Invalid request size.", 400);
    if (length > MAX_REQUEST_BYTES) throw new RequestBodyError("Request body exceeds the 1 MiB limit.", 413);
  }
  if (!request.body) throw new RequestBodyError("A JSON request body is required.", 400);

  const reader = request.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      if (!value) continue;
      total += value.byteLength;
      if (total > MAX_REQUEST_BYTES) {
        try { await reader.cancel(); } catch { /* Stream may already be closed. */ }
        throw new RequestBodyError("Request body exceeds the 1 MiB limit.", 413);
      }
      chunks.push(value);
    }
  } finally {
    try { reader.releaseLock(); } catch { /* Runtime may already have released it. */ }
  }

  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }

  let text;
  try { text = new TextDecoder("utf-8", { fatal: true }).decode(bytes); }
  catch { throw new RequestBodyError("Request body must be valid UTF-8.", 400); }

  try { return JSON.parse(text); }
  catch { throw new RequestBodyError("Request body must be valid JSON.", 400); }
}

function validateMessages(payload) {
  if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
    throw new RequestBodyError("A JSON object is required.", 400);
  }
  if (!Array.isArray(payload.messages) || payload.messages.length === 0) {
    throw new RequestBodyError("A non-empty messages array is required.", 400);
  }
  if (payload.messages.length > MAX_MESSAGES) {
    throw new RequestBodyError("A chat request cannot contain more than 20 messages.", 400);
  }

  const allowedRoles = new Set(["system", "user", "assistant"]);
  const encoder = new TextEncoder();
  for (const message of payload.messages) {
    if (!message || typeof message !== "object" || Array.isArray(message)) {
      throw new RequestBodyError("Each message must be a JSON object.", 400);
    }
    if (!allowedRoles.has(message.role)) throw new RequestBodyError("A message uses an unsupported role.", 400);
    if (typeof message.content !== "string" || message.content.trim().length === 0) {
      throw new RequestBodyError("Every message must contain non-empty text.", 400);
    }
    if (encoder.encode(message.content).byteLength > MAX_MESSAGE_BYTES) {
      throw new RequestBodyError("A message exceeds the 256 KiB limit.", 413);
    }
  }
  return payload.messages;
}

async function readBoundedResponse(response) {
  if (!response.body) return new Uint8Array(0);
  const reader = response.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      if (!value) continue;
      total += value.byteLength;
      if (total > MAX_RESPONSE_BYTES) {
        try { await reader.cancel(); } catch { /* Stream may already be closed. */ }
        throw new UpstreamResponseTooLargeError("AI service response exceeds the 4 MiB limit.");
      }
      chunks.push(value);
    }
  } finally {
    try { reader.releaseLock(); } catch { /* Runtime may already have released it. */ }
  }

  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return bytes;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method !== "POST" || url.pathname !== "/v1/chat/completions") {
      return jsonError("Not found.", 404);
    }

    const accountId = env.CLOUDFLARE_ACCOUNT_ID;
    if (typeof env.ARAZO_ACCESS_SECRET !== "string" || env.ARAZO_ACCESS_SECRET.length < 32 ||
        !env.CLOUDFLARE_API_TOKEN ||
        typeof accountId !== "string" || !/^[a-f0-9]{32}$/i.test(accountId)) {
      return jsonError("Worker secrets or account configuration are missing or invalid.", 503);
    }

    const authorization = request.headers.get("Authorization") || "";
    if (!constantTimeEqual(authorization, "Bearer " + env.ARAZO_ACCESS_SECRET)) {
      return jsonError("Unauthorized.", 401);
    }

    if (!env.ARAZO_RATE_LIMITER || typeof env.ARAZO_RATE_LIMITER.limit !== "function") {
      return jsonError("The Worker rate-limit binding is not configured.", 503);
    }
    // ARAZO is a personal client: use its authenticated shared API secret as
    // the limiter key so mobile carrier NAT does not throttle unrelated users.
    let rateLimit;
    try { rateLimit = await env.ARAZO_RATE_LIMITER.limit({ key: env.ARAZO_ACCESS_SECRET }); }
    catch { return jsonError("Rate limiting is temporarily unavailable.", 503); }
    if (!rateLimit || rateLimit.success !== true) {
      return jsonError("Too many requests. Please try again in one minute.", 429, { "Retry-After": "60" });
    }

    if (!(request.headers.get("Content-Type") || "").toLowerCase().startsWith("application/json")) {
      return jsonError("Content-Type must be application/json.", 415);
    }

    let messages;
    try { messages = validateMessages(await readBoundedJson(request)); }
    catch (error) {
      if (error instanceof RequestBodyError) return jsonError(error.message, error.status);
      return jsonError("The request body could not be read.", 400);
    }

    const configuredModel =
      typeof env.CLOUDFLARE_MODEL === "string" &&
      env.CLOUDFLARE_MODEL.trim().length > 0 &&
      env.CLOUDFLARE_MODEL.length <= 128
        ? env.CLOUDFLARE_MODEL.trim()
        : DEFAULT_MODEL;

    const upstreamUrl = UPSTREAM_BASE + accountId + "/ai/v1/chat/completions";
    const controller = new AbortController();
    const abortForClient = () => controller.abort();
    request.signal.addEventListener("abort", abortForClient, { once: true });
    const timeoutId = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);

    try {
      const upstream = await fetch(upstreamUrl, {
        method: "POST",
        headers: {
          "Authorization": "Bearer " + env.CLOUDFLARE_API_TOKEN,
          "Content-Type": "application/json",
          "Accept": "application/json"
        },
        body: JSON.stringify({ model: configuredModel, messages, stream: false }),
        signal: controller.signal
      });
      // Keep the timeout active until the entire upstream body is read, and
      // bound it in memory before returning it to the Android client.
      const responseBytes = await readBoundedResponse(upstream);
      return new Response(responseBytes, {
        status: upstream.status,
        headers: {
          "Content-Type": upstream.headers.get("Content-Type") || "application/json",
          "Cache-Control": "no-store"
        }
      });
    } catch (error) {
      if (error instanceof UpstreamResponseTooLargeError) {
        return jsonError(error.message, 502);
      }
      const timedOut = controller.signal.aborted && !request.signal.aborted;
      return jsonError(
        timedOut ? "The AI service timed out." : "The AI service could not be reached.",
        timedOut ? 504 : 502
      );
    } finally {
      clearTimeout(timeoutId);
      request.signal.removeEventListener("abort", abortForClient);
    }
  }
};
