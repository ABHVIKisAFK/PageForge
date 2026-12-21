# PageForge

<p align="center">
  <img src="assets/pageforge-logo.jpg" alt="PageForge logo" width="640" />
</p>

PageForge is an Android document workspace for capturing pages you can access, extracting text with OCR, rebuilding readable documents, managing PDFs and asking questions about document content.

## Download

**Current public release: PageForge 1.0.0**

Download the signed APK from the [official PageForge Releases page](https://github.com/ABHVIKisAFK/PageForge/releases/latest).

- APK: `PageForge-1.0.0.apk`
- Checksum: `PageForge-1.0.0.sha256`
- The APK is signed and its signature is verified before publication.

Install updates from the same official release page. Updates must be signed with the same PageForge release key and have a higher Android version code.

### Installation and Play Protect

PageForge is distributed as an APK outside Google Play, so Play Protect may show a warning or flag the app. Download only from the official Releases page, keep Play Protect enabled and review Android's permission prompts before installing. If Play Protect blocks the APK, do not bypass the block.

An APK signature confirms the app's publisher identity and that the signed APK has not been altered. It does not guarantee that an app is harmless or replace a security scan.

## Features

### Capture pages
Capture pages from a document viewer you can access normally. Floating Extract and Stop controls assist the user-initiated capture workflow, help with scrolling, avoid saving identical frames and combine captured pages into a PDF.

### Extract text with OCR
Import PDFs or images and recognise their text. PageForge supports on-device recognition and hosted OCR when an internet connection is available. OCR progress can be recovered after interruptions, and extracted text can be reviewed before export.

### Rebuild documents
Turn recognised text into a cleaner, more readable document. Review the result, adjust supported formatting and export it as a PDF or text file. Custom TTF and OTF fonts are supported.

### Read and manage documents
Open saved PDFs in the built-in viewer, browse PageForge files and share supported documents from the app.

### AI Reader
Ask questions about an imported PDF or extracted text. The AI Reader uses relevant document content to help answer questions. It requires an internet connection and sends the selected content to PageForge's hosted AI service.

### Personalise the app
Choose light or dark appearance, adjust text size and use supported custom fonts.

## Privacy and security

- Imported files and generated documents are stored on your device by default.
- Basic on-device OCR can run without sending document content to a hosted OCR service.
- Hosted OCR and AI Reader features send the relevant document content to the configured PageForge service for processing.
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
