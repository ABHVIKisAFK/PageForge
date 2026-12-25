# PageForge

<p align="center">
  <img src="assets/pageforge-logo.jpg" alt="PageForge logo" width="640" />
</p>

PageForge is an Android document workspace for capturing pages you can access, recognising text, rebuilding readable documents, managing PDFs and asking questions about document content.

## Download

- **Mobile edition:** Download the signed APK from the [official PageForge Releases page](https://github.com/ABHVIKisAFK/PageForge/releases/latest).
- **Tablet edition:** Download the signed tablet APK from the [permanent tablet release](https://github.com/ABHVIKisAFK/PageForge/releases/tag/tablet-2026.12.25) or [download the APK directly](https://github.com/ABHVIKisAFK/PageForge/releases/download/tablet-2026.12.25/PageForge-tablet-signed.apk).

The tablet APK installs separately from the mobile edition. It uses package ID `com.pageforge.capture.tablet` and the same PageForge release signing key. The release asset does not have the 14/30-day Actions artifact expiry.

Install future updates from the official PageForge release/build links. Updates must use the same signing key and a higher Android version code.

### Installation and Play Protect

PageForge is distributed as an APK outside Google Play, so Play Protect may show a warning or flag the app. Download only from the official PageForge links. Keep Play Protect enabled.

## Features

### Capture pages
Capture pages from a document viewer you can access normally. Floating Extract and Stop controls assist the user-initiated capture workflow, help with scrolling, avoid saving identical frames and combine captured pages into a PDF.

### Extract text with OCR
Import PDFs or images and recognise their text. On-device OCR runs locally using ML Kit. You can also connect your own Gemini Vision, OCR.space or compatible custom vision provider in Settings → API keys. Page images are sent directly to the provider you choose only when you select an online provider. OCR progress can be recovered after interruptions, and extracted text can be reviewed before export.

### Rebuild documents
Turn recognised text into a cleaner, more readable document. Review the result, adjust supported formatting and export it as a PDF or text file. Custom TTF and OTF fonts are supported.

### Read and manage documents
Open saved PDFs in the built-in viewer, browse PageForge files and share supported documents from the app.

### AI Reader
Ask questions about an imported PDF or extracted text. PDF text extraction runs on-device. Connect Groq, Gemini or a compatible AI provider in Settings → API keys. Document excerpts are sent directly from the device to the provider you select when you ask a question.

### API key storage and app updates

API keys are encrypted with Android Keystore and stored in PageForge's app-private preferences. They are retained during normal in-place app updates when the package name and signing certificate stay the same.

Do not replace or regenerate the release keystore. Installing an APK signed with a different certificate requires uninstalling the old app, which erases its private API keys and other app data. Uninstalling the app or clearing its storage also erases locally stored keys. Unsigned/debug preview APKs are not the update path for signed public releases.

## API providers

Open **Settings → API keys** to configure:

- AI: Groq, Gemini or a custom OpenAI-compatible Chat Completions endpoint.
- OCR: On-device ML Kit, Gemini Vision, OCR.space or a custom OpenAI-compatible vision endpoint.
- Common AI endpoint presets, including OpenAI, OpenRouter, DeepSeek, Together AI, Mistral, Cerebras and Fireworks AI.

Custom AI providers must support Chat Completions requests with Bearer authentication. Custom OCR providers must also support image inputs using `image_url` data URLs. Provider rates, limits and privacy terms are controlled by the provider.

## Privacy and security

- PageForge does not provide a hosted OCR or AI service.
- On-device OCR and PDF text extraction keep document content on your phone.
- If you select an online BYOK provider, the relevant page image or document excerpts are sent directly to that provider using your own API key.
- API keys are encrypted with Android Keystore and stored in app-private storage on the device. They are not included in the APK or repository.
- Screen capture is started through Android's system permission flow. Floating capture and scrolling assistance require the relevant overlay and Accessibility capabilities.
- The Accessibility Service supports user-initiated scrolling assistance. Its configuration does not request access to window content; it observes scroll events to detect when a page has settled and sends scroll gestures.

Do not submit sensitive documents to online providers unless you are comfortable with their data handling.

## Limitations and responsible use

- On-device ML Kit OCR primarily recognises Latin-script text. Use your own configured online vision provider for other supported languages or more advanced recognition.
- OCR accuracy varies with image quality, language, handwriting and page layout. Review important results.
- Complex tables and handwriting may need manual correction.
- Large or high-resolution documents can take longer and use significant storage.
- Secure or protected screens cannot be captured.
- PageForge does not bypass DRM, subscriptions, secure-screen protections or other access controls.
- Only capture or reproduce documents you own or are authorised to use.

## Repository

- [Source code](https://github.com/ABHVIKisAFK/PageForge)
- [Releases](https://github.com/ABHVIKisAFK/PageForge/releases)
