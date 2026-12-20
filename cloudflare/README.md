# PageForge OCR backup worker

This worker provides the OCR.space Engine 3 fallback used by the PageForge 0.3.3 Android app.

## Deploy

From this directory:

```sh
npx wrangler secret put OCR_SPACE_API_KEY
npx wrangler deploy
```

Do not put the OCR.space API key in source control or inside the Android app. The worker reads it from the Cloudflare secret named `OCR_SPACE_API_KEY`.

The worker accepts one JPEG, PNG or WebP data URL per POST and enforces a 1 MB image limit. It also applies a best-effort per-IP limit of 10 requests per minute. The in-memory limiter is not a substitute for a Cloudflare Rate Limiting binding or other edge-level protection before public distribution.

The GET health check does not call OCR.space and does not consume OCR quota.
