# PageForge AI backend deployment

PageForge's Android app uses its built-in hosted API endpoint. Provider keys remain on Vercel and are never included in the APK.

## OCR providers

- Primary: Gemini API, using `GEMINI_API_KEY`.
- Default OCR model: `gemini-3.8-flash` (override with `GEMINI_OCR_MODEL`).
- Server fallback: Groq vision, using `GROK_API_KEY` or the backwards-compatible `GROQ_API_KEY`.
- Offline fallback: Android ML Kit when the hosted OCR service cannot return a usable transcription.

The Android app renders PDF pages locally, sends one compressed page image at a time to `POST /api/v1/ocr`, and appends the returned transcription with its page number. The user does not need to install the Gemini app or copy text between apps.

## Vercel environment

In the existing `pageforge-ai-api` project, confirm these Production environment variables:

- `GEMINI_API_KEY`: required for Gemini-first OCR.
- `GEMINI_OCR_MODEL`: optional; defaults to `gemini-3.8-flash`.
- `GROK_API_KEY` or `GROQ_API_KEY`: recommended fallback for Gemini errors or rate limits.
- `OCR_MODEL`: optional Groq fallback model; defaults to `qwen/qwen3.8-27b`.

Redeploy Production after changing environment variables. The Android app already contains the API endpoint, so no key or URL needs to be entered in the APK.

## Verify

Open the deployed `/api/health` endpoint. It reports whether Gemini and Groq are configured without exposing their keys. Confirm that `providers.gemini` is `true`.

## Processing and limits

- The app processes up to 1,000 PDF pages in a run.
- Each page is sent separately so a failed page can fall back without losing the rest of the document.
- OCR uses a separate server-side rate-limit bucket from chat, allowing up to 60 page requests per minute per server instance.
- Gemini provider rate limits can still apply. When Gemini fails or is rate-limited, the endpoint attempts Groq; Android ML Kit remains the final offline fallback.
- Cloud OCR sends page images to the hosted AI service. Keep sensitive documents offline.
- The in-memory server rate limiter is best-effort and resets when a serverless instance restarts.
