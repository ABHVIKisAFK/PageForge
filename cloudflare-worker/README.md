# PageForge AI backend (Cloudflare Worker + Groq)

This Worker keeps the Groq API key on Cloudflare, not in the Android APK or Git repository.

## Deploy

1. Install Wrangler: `npm install -g wrangler`.
2. From this directory, sign in: `wrangler login`.
3. Create a Groq API key in your Groq account.
4. Add it as an encrypted Worker secret: `wrangler secret put GROQ_API_KEY`.
5. Confirm `GROQ_MODEL` in `wrangler.toml` is currently available to your Groq account. Change it if necessary.
6. Deploy: `wrangler deploy`.
7. Test the public health endpoint: `https://YOUR-WORKER.workers.dev/health`.

The Worker configures `GROQ_MODEL` for document chat and `GROQ_VISION_MODEL` (`qwen/qwen3.8-27b`) for image-based OCR. The vision model supports image input and OCR according to the [Groq vision documentation](https://console.groq.com/docs/vision). The rate-limit binding in wrangler.toml is an initial per-IP safeguard (8 requests per minute). Cloudflare may require the rate-limit namespace to be provisioned or adjusted in the dashboard for your account. Review current Cloudflare limits and configure an overall spending/usage alert in Groq as well.

## Android configuration

Set the deployed Worker URL in PageForge Settings. Do not put the Groq key in the app. The app sends only the user's question and extracted document text to this Worker.

## API

POST `/v1/chat`

```json
{
  "question": "What is the main idea?",
  "documentText": "[Page 1]\n..."
}
```

The Worker also exposes POST `/v1/ocr`, which accepts one JPEG or PNG page as a data URL and returns a faithful transcription from the configured vision model. The Android app only sends page images when the user explicitly enables **Enhanced handwriting OCR**. Ordinary OCR remains on-device. The Worker enforces image and text request-size limits, model selection from server configuration, and per-IP request throttling. `/health` reports whether chat and vision OCR are configured.

## Enhanced OCR request\n\n`POST /v1/ocr` accepts `{ "imageData": "data:image/jpeg;base64,...", "pageNumber": 1 }`. Keep requests to one page at a time and do not send documents unless you are comfortable processing that page through the hosted AI service.\n\n## Important security note

A public mobile app cannot safely authenticate itself with a static secret embedded in its APK. IP rate limiting is a baseline abuse control, not strong user authentication and not a guarantee against distributed abuse. Before public distribution, add real user authentication (for example, Firebase Authentication verified by the Worker), stricter per-user quotas, and monitoring. Never commit secrets or paste them into issue trackers.
