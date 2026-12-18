# PageForge AI backend deployment

PageForge's Android app uses the built-in production address:

`https://pageforge-ai-api.vercel.app`

The backend is a small Vercel Node.js API. It keeps `GROQ_API_KEY` on the server and exposes:

- `GET /api/health`
- `POST /api/v1/ocr`
- `POST /api/v1/chat`

## One-time setup

1. Sign in to Vercel and choose **Add New → Project**.
2. Import `ABHVIKisAFK/PageForge` from GitHub.
3. Name the Vercel project exactly `pageforge-ai-api`.
4. In **Project Settings → Environment Variables**, add `GROQ_API_KEY` and paste the Groq key. Set it for Production and Preview if you want both environments to work.
5. Optionally add `OCR_MODEL=qwen/qwen3.8-27b` and `GROQ_MODEL=openai/gpt-oss-20b`. These are already the defaults.
6. Deploy. The Android app is already configured for the production domain; no endpoint needs to be pasted into PageForge.

Vercel will automatically redeploy the API when the connected repository's production branch changes.

## Verify

Open `https://pageforge-ai-api.vercel.app/api/health`. A configured service returns JSON with `ok: true` and `configured: true`.

If the project URL is different because the requested Vercel domain is unavailable, update `BASE_URL` in `PageForgeApi.java` and rebuild the APK. Do not put the Groq key in Android code, Gradle files, or the APK.

## Notes

- OCR uses Groq's `qwen/qwen3.8-27b` vision model by default.
- Document questions use `openai/gpt-oss-20b` by default.
- The API applies a best-effort in-memory per-IP throttle. It resets when a serverless instance restarts and is not a global abuse-prevention system.
- On-device ML Kit OCR remains the fallback when the hosted AI service cannot be reached.
