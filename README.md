# PageForge

<p align="center">
  <img src="assets/pageforge-logo.jpg" alt="PageForge logo" width="640" />
</p>

PageForge is an Android document workspace for capturing pages you can access, extracting text with OCR, rebuilding readable documents, managing PDFs and asking questions about document content.

## Download



Download the signed APK from the [official PageForge Releases page](https://github.com/ABHVIKisAFK/PageForge/releases/latest).

- APK: latest signed release APK
- Checksum: accompanying SHA-256 checksum file
- The APK is signed and its signature is verified before publication.

Install updates from the same official release page. Updates must be signed with the same PageForge release key and have a higher Android version code.

### Installation and Play Protect

PageForge is distributed as an APK outside Google Play, so Play Protect may show a warning or flag the app. Download only from the official Releases page. 

## Features

### Capture pages
Capture pages from a document viewer you can access normally. Floating Extract and Stop controls assist the user-initiated capture workflow, help with scrolling, avoid saving identical frames and combine captured pages into a PDF.

### Extract text with OCR
Import PDFs or images and recognise their text. PageForge supports on-device recognition, built-in cloud OCR, Gemini Vision, OCR.space and compatible custom vision providers. Provider choice is configurable in Settings → API keys. OCR progress can be recovered after interruptions, and extracted text can be reviewed before export.

### Rebuild documents
Turn recognised text into a cleaner, more readable document. Review the result, adjust supported formatting and export it as a PDF or text file. Custom TTF and OTF fonts are supported.

### Read and manage documents
Open saved PDFs in the built-in viewer, browse PageForge files and share supported documents from the app.

### AI Reader
Ask questions about an imported PDF or extracted text. The AI Reader uses relevant document content to help answer questions. Connect Groq, Gemini or a compatible OpenAI Chat Completions provider in Settings → API keys. Requests go directly from the device to the selected provider.

### API key storage and app updates

API keys are encrypted with Android Keystore and stored in PageForge's app-private preferences. They are retained during normal in-place app updates when the package name and signing certificate stay the same. The signed release workflow always uses the persistent `pageforge-release.jks` GitHub Actions secret and verifies the APK certificate against that keystore before publishing.

Do not replace or regenerate the release keystore. Installing an APK signed with a different certificate requires uninstalling the old app, which erases its private API keys and other app data. Uninstalling the app or clearing its storage also erases locally stored keys. Unsigned/debug preview APKs are not the update path for signed public releases.

## API providers

Open **Settings → API keys** to configure:

- AI: Groq, Gemini or a custom OpenAI-compatible Chat Completions endpoint.
- OCR: PageForge Cloud, Gemini Vision, OCR.space or a custom OpenAI-compatible vision endpoint.
- Common AI endpoint presets, including OpenAI, OpenRouter, DeepSeek, Together AI, Mistral, Cerebras and Fireworks AI.

Custom AI providers must support Chat Completions requests with Bearer authentication. Custom OCR providers must also support image inputs using `image_url` data URLs. Provider rates, limits and privacy terms are controlled by the provider.

## Personalise the app
Choose light or dark appearance, adjust text size and use supported custom fonts.

## Privacy and security

- Imported files and generated documents are stored on your device by default.
- Basic on-device OCR can run without sending document content to a hosted OCR service.
- PageForge Cloud OCR sends page images to the PageForge service. When Gemini, OCR.space or a custom OCR provider is selected, page images are sent directly to that provider.
- AI Reader sends the selected document excerpts directly to the configured AI provider when you submit a question.
- API keys are encrypted with Android Keystore and stored in app-private storage on the device. They are not included in the APK or repository.
- Screen capture is started through Android's system permission flow. Floating capture and scrolling assistance require the relevant overlay and Accessibility capabilities.
- The Accessibility Service supports user-initiated scrolling assistance. Its configuration does not request access to window content; it observes scroll events to detect when a page has settled and sends scroll gestures.

Do not submit sensitive documents to hosted features unless you are comfortable with that processing. For details about data handling, review the in-app disclosures and the service configuration before use.

## Limitations and responsible use

- OCR accuracy varies with image quality, language, handwriting and page layout. Review important results.
- Complex tables and handwriting may need manual correction.
- Large or high-resolution documents can take longer and use significant storage.
- Secure or protected screens cannot be captured.
- PageForge does not bypass DRM, subscriptions, secure-screen protections or other access controls.
- Only capture or reproduce documents you own or are authorised to use.

## Repository

- [Source code](https://github.com/ABHVIKisAFK/PageForge)
- [Releases](https://github.com/ABHVIKisAFK/PageForge/releases)
