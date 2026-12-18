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

The rate-limit binding in wrangler.toml is an initial per-IP safeguard (8 requests per minute). Cloudflare may require the rate-limit namespace to be provisioned or adjusted in the dashboard for your account. Review current Cloudflare limits and configure an overall spending/usage alert in Groq as well.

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

The Worker enforces input-size limits, a low output-token ceiling, model selection from server configuration, and per-IP request throttling. Answers are instructed to use only supplied excerpts and cite supplied page labels.

## Important security note

A public mobile app cannot safely authenticate itself with a static secret embedded in its APK. IP rate limiting is a baseline abuse control, not strong user authentication and not a guarantee against distributed abuse. Before public distribution, add real user authentication (for example, Firebase Authentication verified by the Worker), stricter per-user quotas, and monitoring. Never commit secrets or paste them into issue trackers.
