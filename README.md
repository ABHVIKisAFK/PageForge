# PageForge

PageForge is a document workspace that turns pages, PDFs and images into text you can search, edit, organise and understand.

It brings document capture, text recognition, document reconstruction, PDF reading and AI-assisted reading together in one app.

## Install PageForge

**Download the latest signed Android APK:** [PageForge for Android](https://github.com/ABHVIKisAFK/PageForge/releases/latest)

Open the latest release and download `PageForge-0.3.9.apk`. Check the SHA-256 checksum file published beside it if you want to verify the download. Install only releases published by this repository. Android may ask you to confirm installation from your browser or file manager. Keep Play Protect enabled.

If no release is published yet, the maintainer must configure the four Android signing secrets described in [the release signing guide](android-capture/RELEASE_SIGNING.md), then run **Actions → PageForge signed Android release**. The debug APK in Actions is for development and testing, not the recommended public install.

## What PageForge can do

### Capture pages
Capture pages from a document viewer you can access normally. PageForge provides floating Extract and Stop controls, can assist with scrolling, avoids saving identical frames and combines captured pages into a PDF.

### Extract text with OCR
Import PDFs or images and recognise their text. PageForge can use on-device recognition or its hosted OCR service when an internet connection is available. OCR progress can be recovered after interruptions, and extracted text can be reviewed before export.

### Rebuild documents
Turn recognised text into a cleaner, more readable document. Review the result, adjust supported formatting and export it as a PDF or text file. Custom TTF and OTF fonts are supported in the reconstruction experience.

### Read and manage documents
Open saved PDFs in the built-in viewer, browse PageForge files, and access captured pages and generated documents. Supported files can also be shared from the app.

### Understand documents with AI
Ask the AI Reader questions about an imported PDF or extracted text. It uses relevant document content to help answer questions. This feature requires an internet connection and sends the selected content to PageForge's hosted AI service.

### Make the app yours
Choose light or dark appearance, adjust text size and use supported custom fonts.

## Privacy and security

PageForge keeps imported files and generated documents on your device by default. Basic on-device text recognition is available without relying on hosted services. Hosted OCR and the AI Reader require an internet connection.

When a feature uses hosted OCR or AI, relevant document content is sent to the configured PageForge service for processing. Do not submit sensitive documents unless you are comfortable with that processing. Never share signing keys, passwords or service credentials.

PageForge uses Android's system permission prompts for screen capture and requires the relevant overlay and accessibility capabilities for its user-initiated floating capture and scrolling features. These permissions are disclosed in the app documentation. Keep Android and Play Protect protections enabled.

## Important limitations

- OCR accuracy depends on image quality, language, handwriting and page layout. Always review important results.
- Complex tables and handwriting may need manual correction.
- Large or high-resolution documents can take longer and use significant storage.
- Secure or protected screens cannot be captured.
- PageForge does not bypass DRM, subscriptions, secure-screen protections or other access controls.
- Only capture or reproduce documents you own or are authorised to use.
