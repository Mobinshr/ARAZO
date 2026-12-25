export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method !== "POST" || url.pathname !== "/v1/chat/completions") {
      return Response.json({ error: { message: "Not found" } }, { status: 404 });
    }

    if (!env.ARAZO_ACCESS_SECRET || !env.CLOUDFLARE_API_TOKEN || !env.CLOUDFLARE_ACCOUNT_ID) {
      return Response.json(
        { error: { message: "Worker secrets or account configuration are missing." } },
        { status: 503 }
      );
    }

    const authorization = request.headers.get("Authorization") || "";
    if (authorization !== "Bearer " + env.ARAZO_ACCESS_SECRET) {
      return Response.json({ error: { message: "Unauthorized" } }, { status: 401 });
    }

    let payload;
    try {
      payload = await request.json();
    } catch {
      return Response.json({ error: { message: "Request body must be valid JSON." } }, { status: 400 });
    }

    if (!payload || !Array.isArray(payload.messages) || payload.messages.length === 0) {
      return Response.json({ error: { message: "A non-empty messages array is required." } }, { status: 400 });
    }

    const selectedModel =
      typeof payload.model === "string" && payload.model.length > 0
        ? payload.model
        : (env.CLOUDFLARE_MODEL || "@cf/meta/llama-3.1-8b-instruct");

    const upstreamUrl =
      "https://api.cloudflare.com/client/v4/accounts/" +
      env.CLOUDFLARE_ACCOUNT_ID +
      "/ai/v1/chat/completions";

    const upstream = await fetch(upstreamUrl, {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + env.CLOUDFLARE_API_TOKEN,
        "Content-Type": "application/json",
        "Accept": "application/json"
      },
      body: JSON.stringify({
        model: selectedModel,
        messages: payload.messages,
        stream: false
      })
    });

    return new Response(upstream.body, {
      status: upstream.status,
      headers: {
        "Content-Type": upstream.headers.get("Content-Type") || "application/json",
        "Cache-Control": "no-store"
      }
    });
  }
};
