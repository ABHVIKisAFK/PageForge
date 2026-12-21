# PageForge

<p align="center">
  <img src="assets/pageforge-logo.jpg" alt="PageForge logo" width="640" />
</p>

PageForge is an Android document workspace for capturing pages you can access, extracting text with OCR, rebuilding readable documents, managing PDFs and asking questions about document content.

## Download

**Current public release: PageForge 0.3.9**

Download the signed APK from the [official PageForge Releases page](https://github.com/ABHVIKisAFK/PageForge/releases/latest).

- APK: `PageForge-0.3.9.apk`
- Checksum: `PageForge-0.3.9.sha256`
- The APK is built by the repository's signed-release workflow and its APK signature is verified before publication.
- Install updates from the same official release page. Updates must be signed with the same PageForge release key and have a higher Android version code.

The repository may also contain debug APKs in CI artifacts or preview builds. **Those are for development and testing, not the recommended public download.** Use the signed APK attached to the stable GitHub Release.

### Installation and Play Protect

PageForge is distributed directly as an APK rather than through Google Play. Android may display installation or Play Protect notices for apps installed outside the Play Store. PageForge's release process signs the APK, but signing does not certify an app as harmless or guarantee that Play Protect will approve it.

- Keep Google Play Protect and Android security protections enabled.
- Download only from the official Releases page linked above.
- Review Android's permission prompts and grant only permissions you understand.
- If Play Protect blocks the APK, do not disable protection or work around the block. Stop installation and report the detection to the maintainer so it can be investigated and, where appropriate, submitted to Google for review.
- A valid APK signature confirms the APK was signed and has not been altered since signing. It is not a malware scan or a guarantee of safety.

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

## Development

The normal CI/debug APK is intended for development and testing. Public stable APKs are produced by **Actions → PageForge signed Android release**.

Release signing is configured through GitHub Actions secrets. See [Android release signing](android-capture/RELEASE_SIGNING.md). Never commit the keystore, passwords, API keys or other credentials.

To publish an update:
1. Update `versionName` and increment `versionCode` in `android-capture/app/build.gradle`.
2. Commit and push the changes to `main`.
3. Run **Actions → PageForge signed Android release** on `main`.
4. Confirm the workflow succeeds and the new signed APK and SHA-256 file appear in the GitHub Release.

The workflow reads the version from Gradle, verifies the APK signature and version, and names the release assets accordingly. Keep using the original release keystore for every direct-APK update.

## Repository

- [Source code](https://github.com/ABHVIKisAFK/PageForge)
- [Releases](https://github.com/ABHVIKisAFK/PageForge/releases)
- [Actions](https://github.com/ABHVIKisAFK/PageForge/actions)
- [Release signing guide](android-capture/RELEASE_SIGNING.md)
