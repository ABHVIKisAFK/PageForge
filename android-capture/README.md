# PageForge for Android

PageForge 0.3.9 is an Android document workspace for page capture, OCR, document reconstruction, PDF viewing and AI-assisted reading.

## Main features

### Home and document workspace
The home screen provides shortcuts to OCR, viewer capture and the saved document viewer. The app also includes dedicated screens for the AI Reader, PDF conversion, reconstruction and settings.

### Viewer capture
PageForge can capture pages from a document viewer that you can access normally.

- Android displays its screen-capture permission prompt before a session.
- The floating PageForge controls provide explicit Extract and Stop actions.
- Automatic scrolling uses the PageForge accessibility service to dispatch requested scroll gestures and observe scroll events.
- Capture waits for the page to settle and skips identical frames.
- Secure or protected windows may appear blank. PageForge does not bypass secure-screen protections, DRM, subscriptions or access controls.

Captured page images and the resulting visual PDF are saved in PageForge's device folders. If PDF creation fails, the original captured images remain available.

### OCR and exports
Import a PDF or image through Android's document picker.

- On-device text recognition is available through ML Kit.
- Hosted OCR is available through the PageForge OCR service.
- The hosted OCR flow supports fallback handling when a provider is unavailable.
- OCR progress is saved so a job can recover after interruptions.
- Extracted text can be reviewed and exported, including as a plain TXT file.

Recognition quality depends on image clarity, language and document layout. Handwriting and complex tables may need manual correction.

### Document reconstruction
The reconstruction workspace formats recognised text into a more readable document. You can review the result, adjust supported formatting and export the reconstructed document as PDF or text.

Imported TTF and OTF fonts can be used for the reconstruction preview and output. Font changes affect presentation, not the recognised source text.

### PDF viewer and saved files
The saved-files area lists PageForge documents and captured or converted page images. Open or share supported files from the app. The PDF viewer is intended for reading documents saved on the device.

### AI Reader
The AI Reader can answer questions about an imported PDF or extracted text. It uses the hosted PageForge API, so an internet connection is required. Do not send sensitive documents unless you are comfortable using the hosted service.

### App appearance
Settings includes light and dark appearance, text-size controls and custom font support where available.

## Where files are saved

PageForge stores its generated files in app-specific folders under shared media storage, including:

- `Documents/PageForge/` for generated documents and PDFs.
- `Pictures/PageForge/` for captured and converted page images.

The Saved files screen provides access to supported outputs.

## Build with Android Studio

1. Open the `android-capture` directory in Android Studio.
2. Let Gradle sync finish.
3. Use Java 17 and Android SDK 35.
4. Select the app run configuration and build the debug APK.

The GitHub Actions workflow also builds and validates a debug APK. A successful run publishes the APK as the `pageforge-capture-debug-apk` artifact.

## Release signing

The CI debug APK is intended for development and testing. For a stable signed release APK or Android App Bundle, follow [the release signing guide](RELEASE_SIGNING.md). Never commit a signing key or passwords to the repository.

## Permissions

- **Screen capture:** Android's MediaProjection consent prompt, shown for each capture session.
- **Display over other apps:** used by the floating Extract and Stop controls.
- **Accessibility:** used for user-requested scroll gestures and scroll-event observation.
- **Notifications:** used for capture and background OCR status.
- **Internet:** used by hosted OCR and the AI Reader.

## Compatibility and limits

- Android 10 (API 29) or newer.
- Secure or blacked-out screens cannot be captured.
- Password-protected PDFs that Android cannot open cannot be converted.
- Large or high-resolution documents can require substantial storage and processing time.
- OCR output should be checked when accuracy matters.
- Only process documents you own or are authorised to reproduce.
