> ⚠️ **PLAY PROTECT NOTICE**
> 
> PageForge is currently distributed as a preview APK and may trigger a Google Play Protect warning or installation block. A warning does not by itself prove the app is malware, but it also does not certify the app as safe. **Do not disable Play Protect or bypass a security block.** If installation is blocked, stop and report the detection so it can be investigated. Download builds only from the official [PageForge Releases](https://github.com/ABHVIKisAFK/PageForge/releases) page.
>
> 

# PageForge

<p align="center">
  <img src="assets/pageforge-logo.jpg" alt="PageForge logo" width="640" />
</p>

PageForge is a document workspace that turns pages, PDFs and images into text you can search, edit, organise and understand.

It brings document capture, text recognition, document reconstruction, PDF reading and AI-assisted reading together in one app.

## Install PageForge

**Temporary preview build (unsigned debug APK):** [PageForge Preview Releases](https://github.com/ABHVIKisAFK/PageForge/releases).

The preview release will contain the APK and its SHA-256 checksum. GitHub also automatically provides source-code ZIP and TAR.GZ archives for the release tag. This is a development build, not the signed public release. It may trigger Android or Play Protect warnings, and it may not install over a copy signed with a different key. Do not disable Play Protect or bypass a security block.

**The signed public APK will be published here:** [PageForge Releases](https://github.com/ABHVIKisAFK/PageForge/releases/latest). After release signing is configured, the signed build will replace the preview as the recommended download.

To prepare the signed release, configure the four Android signing secrets described in [the release signing guide](android-capture/RELEASE_SIGNING.md), then run **Actions → PageForge signed Android release**.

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

## Play Protect and installation notice

PageForge is an independently developed Android app distributed directly as an APK from this repository. Because it is sideloaded and uses Android's screen-capture, overlay and optional Accessibility capabilities for its document-capture workflow, Android or Google Play Protect may show security warnings or block installation. A warning is not proof by itself that an app contains malware, but it must be taken seriously and this notice is not a safety certification.

PageForge's Accessibility Service is used for user-initiated scrolling assistance. Its configuration does not request access to window content; it observes scroll events to detect when a page has settled and sends scroll gestures. Screen capture is separately started by the user through Android's system permission flow.

- Keep Google Play Protect enabled. Do not disable device protections to install PageForge.
- Download only from the [official PageForge Releases page](https://github.com/ABHVIKisAFK/PageForge/releases/latest).
- Check the SHA-256 checksum published with each release to detect download corruption or tampering.
- Review Android's permission prompts and install only if you understand and accept the requested access.
- If Play Protect blocks an installation, do not try to bypass the block. The maintainer should investigate the detection and request Google's review if it appears to be a false positive.

The maintainer cannot guarantee that Play Protect will classify every build as safe. The warning must be resolved through Google's review process or by changing the app's permission design, not by hiding the warning.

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
