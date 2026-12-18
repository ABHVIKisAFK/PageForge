# PageForge AI service (Render + Groq)

This Node.js service replaces the former Cloudflare Worker. It keeps the Groq API key on the server, not in the Android APK or Git repository, and preserves the Android app's existing API contract:

- `GET /health`
- `POST /v1/chat` with `question` and `documentText`

## Deploy with Render Blueprint

1. Sign in to Render and connect the GitHub account that can access this repository.
2. Choose **New → Blueprint** and select `ABHVIKisAFK/PageForge`.
3. Render detects the root `render.yaml` and proposes a service named `pageforge-ai`.
4. Add your Groq key for `GROQ_API_KEY` when prompted. Keep it in Render's environment settings; never put it in GitHub code, the Android app, or chat.
5. Apply the Blueprint and wait for the first deploy to finish.
6. Test `https://YOUR-SERVICE.onrender.com/health`. It should return JSON with `ok: true`.
7. In PageForge → AI Reader, enter `https://YOUR-SERVICE.onrender.com` as the backend URL and save it.

The Blueprint uses the Singapore region, Node.js, `/health` checks, and the Free plan. Render's Free web services spin down after 15 minutes without traffic and can take about a minute to wake up. This is suitable for testing, not guaranteed always-on production service.

## Optional GitHub Actions deploy button

Render automatically deploys commits to the connected branch because `autoDeploy` is enabled in `render.yaml`. For a manual deploy button in GitHub Actions:

1. Open the Render service's **Settings** and create a deploy hook.
2. In GitHub → PageForge → Settings → Secrets and variables → Actions, add repository secret `RENDER_DEPLOY_HOOK_URL` with the complete hook URL.
3. Run **Deploy PageForge AI to Render** from the repository's Actions tab.

Treat the deploy hook URL like a password. Do not paste it into chat or commit it.

## Configuration

Required environment variable:
- `GROQ_API_KEY`: secret Groq API key stored in Render.

Optional environment variable:
- `GROQ_MODEL`: defaults in `render.yaml` to `openai/gpt-oss-20b`. Change it in Render if that model is unavailable to your Groq account.

## Safeguards and limits

- HTTPS is provided by Render.
- JSON request body is limited to 128 KB.
- Questions are limited to 2,000 characters.
- Document excerpts are limited to 24,000 characters.
- Responses are limited to 900 tokens.
- In-memory per-IP throttling allows 8 chat requests per minute per running instance.
- Errors returned to the Android app do not expose the Groq key or raw upstream response.

The in-memory limiter is a basic abuse safeguard, not strong authentication or a guaranteed spending cap. It resets when the service restarts and does not coordinate across multiple instances. Keep the service at one instance while using this basic limiter, monitor Groq usage, and do not treat the free service as production-ready.

## Local checks

Requires Node.js 22 or newer:

```bash
cd render-service
npm test
npm start
```

Then open `http://localhost:10000/health`.

## Privacy

When a user asks a question, PageForge sends the selected page-labelled OCR excerpts and question to this server. The server forwards them to Groq to generate an answer. OCR remains on-device until the user chooses to use AI. Do not submit documents containing information that should remain entirely offline.
