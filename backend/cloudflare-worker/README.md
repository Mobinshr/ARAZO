# ARAZO Cloudflare AI Gateway

This Worker exposes the OpenAI-compatible endpoint `POST /v1/chat/completions`.

## Required configuration

Set the account ID and model in `wrangler.toml`. Store both credentials as Worker secrets; never commit them:

- `ARAZO_ACCESS_SECRET`: a random secret of at least 32 characters. Enter the same value as the API Key in ARAZO when this Worker URL is selected.
- `CLOUDFLARE_API_TOKEN`: a Cloudflare API token with only the required Workers AI permissions.

For local development, copy `.dev.vars.example` to `.dev.vars` and replace both placeholders.

## Rate limiting

The Worker requires the `ARAZO_RATE_LIMITER` binding declared in `wrangler.toml`. It allows 20 requests per minute per authenticated ARAZO API secret and returns HTTP 429 when the threshold is reached. Cloudflare's counters are approximate and maintained per Cloudflare location; they are not a strict global quota. Using the shared API secret as the key avoids unintentionally throttling unrelated people behind the same mobile carrier NAT.

## Validation and tests

The Worker limits each JSON request to 1 MiB, each message to 256 KiB, each chat request to 20 text messages, and each upstream response to 4 MiB. It validates message roles, rejects unsupported content types, applies a 45-second timeout through the complete upstream response body, and fails closed if the rate-limit binding is missing.

Run the dependency-free tests with `npm test`.

Deploy after configuring the account ID and secrets:

```bash
npx wrangler secret put ARAZO_ACCESS_SECRET
npx wrangler secret put CLOUDFLARE_API_TOKEN
npx wrangler deploy
```

The app's API endpoint should be your Worker URL ending in `/v1/chat/completions`. The app's API Key field should contain the value of `ARAZO_ACCESS_SECRET`; the model sent by the client is ignored in favor of `CLOUDFLARE_MODEL` configured on the Worker.
