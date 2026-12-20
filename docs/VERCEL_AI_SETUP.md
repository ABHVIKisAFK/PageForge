# PageForge AI service

The Android AI Reader uses the PageForge API hosted on Vercel. The API keeps its provider credentials on the server and exposes health and chat endpoints.

## One-time setup

1. Import the PageForge repository into Vercel.
2. Set the Vercel project to use the repository root.
3. Add the required provider key as a server-side environment variable named `GROK_API_KEY`.
4. Set the production domain to the address configured in `PageForgeApi.java`, or update that constant if the project uses a different domain.
5. Deploy the project and verify that its health endpoint reports that the service is configured.

Never place the provider key in Android source, app settings, Gradle files or the APK.

## OCR service

Hosted OCR is a separate service. The Android app uses the Cloudflare Worker configured in `PageForgeApi.java` for single-page OCR, batch OCR and its backup route. See [the Cloudflare OCR guide](../cloudflare/README.md) for its deployment and secret configuration.

## Notes

- The AI Reader requires an internet connection.
- On-device ML Kit OCR remains available without the hosted AI service.
- The API uses best-effort request throttling. It should not be treated as a substitute for a dedicated abuse-prevention system.
- Do not send sensitive documents to a hosted service unless you are comfortable with its processing and retention policies.
