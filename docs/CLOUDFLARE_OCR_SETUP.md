# Cloudflare OCR.space fallback

PageForge keeps Gemini as the primary OCR provider through the existing Vercel API. If the Gemini request fails after its retry policy, the Android app sends that page to this Cloudflare Worker, which calls OCR.space Engine 3 server-side.

## Worker

The deployed Worker URL is:

`https://pageforge-ocr.gfff52294.workers.dev`

The source is in [worker.js](../cloudflare/worker.js). In the Cloudflare dashboard, create a Worker and paste this source into its editor. Add an encrypted Worker secret named `OCR_SPACE_API_KEY`; never put the key in this repository, the Android app, or a public issue.

The GET endpoint is a health check. POST accepts JSON:

```json
{"image":"data:image/jpeg;base64,...","mimeType":"image/jpeg"}
```

The response on success is:

```json
{"success":true,"text":"...","provider":"ocr.space","engine":3}
```

## Limits and safeguards

- OCR.space Engine 3 free allowance is limited separately from Engines 1/2. Check the current OCR.space account limits before relying on it.
- OCR.space's free upload limit is 1 MB per image. The Android fallback makes a compressed copy for this provider only; the original bitmap and Gemini request are unchanged.
- If a page cannot be compressed below 1 MB without excessive reduction, the fallback reports an error rather than silently sending an oversized image.
- The Worker never returns or logs the API key.
- The Worker URL is public. Before distributing the APK widely, configure a Cloudflare rate-limiting rule for this Worker route so strangers cannot consume the OCR.space quota. CORS is not authentication and does not protect a native API endpoint.

## Android provider order

1. PageForge calls the existing Vercel OCR endpoint.
2. Gemini remains primary. Existing Gemini retry handling is retained, but quota/rate-limit errors fall through promptly.
3. If the Vercel OCR request still fails, PageForge calls the Cloudflare Worker.
4. Successful text is stored locally and made available to the AI Reader.

The Cloudflare fallback is independent of Vercel deployment and does not require a Vercel redeployment. A new Android APK is required to use the fallback.
