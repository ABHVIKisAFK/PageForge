# PageForge OCR on Cloudflare Workers

This worker is the primary OCR API for PageForge. It exposes:

- `GET /` health check
- `POST /api/v1/ocr` Gemini single-page OCR
- `POST /api/v1/ocr/batch` Gemini two-page OCR
- `POST /backup` OCR.space fallback used when Gemini fails

The Gemini OCR prompt and model selection are kept compatible with the previous API. Set `GEMINI_OCR_MODEL` only if you intentionally want a different model; the default is `gemini-3.5-flash-lite`.

## Required Worker secrets

Set these in Cloudflare before deploying:

```sh
npx wrangler secret put GEMINI_API_KEY
npx wrangler secret put OCR_SPACE_API_KEY
```

Optional model setting:

```sh
npx wrangler secret put GEMINI_OCR_MODEL
```

Do not commit API keys or place them in the Android app.

## Deploy

From the repository root:

```sh
npx wrangler deploy --config cloudflare/wrangler.toml
```

The GitHub Actions deployment workflow also deploys this worker when the Cloudflare credentials are configured as repository secrets `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID`.

The Android app uses the existing `pageforge-ocr.gfff52294.workers.dev` worker hostname. The worker must be deployed with both required secrets before distributing a build that routes primary OCR to it.

## Limits and fallback behaviour

- Two-page requests count as one OCR request.
- The worker applies a best-effort per-isolate limit of 10 requests per minute. Configure Cloudflare Rate Limiting for stronger enforcement before public distribution.
- Each batch contains exactly two images and is size-limited.
- A failed or malformed batch is reported to Android, which falls back to the existing single-page OCR flow.
- If Gemini single-page OCR fails, Android calls `/backup`, which uses OCR.space Engine 3.
- OCR.space accepts images up to 1 MB; Android compresses a copy for this backup path without changing the primary OCR image.
