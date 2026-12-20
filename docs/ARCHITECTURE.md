# PageForge architecture

PageForge is an Android-first document application with two hosted services for network-assisted features.

## Android application

The app lives in `android-capture/` and is written in Java.

- `MainActivity.java` provides the main workspace and navigation.
- `CaptureService.java` manages user-started Android screen capture and captured page sessions.
- `AutoScrollAccessibilityService.java` dispatches requested scroll gestures and observes scroll events.
- `OcrActivity.java` manages document import, OCR progress, recovery and exports.
- `ReconstructionActivity.java` and `TextPdfReconstructionActivity.java` handle reconstructed document presentation and export.
- `AiReaderActivity.java` provides document question answering.
- `PdfSnapPageActivity.java` renders local PDF pages into image files.
- `SavedFilesActivity.java` lists supported saved documents and page images.
- `PageForgeStyle.java` manages shared typography and appearance.

## OCR service

The Android app uses on-device ML Kit text recognition and the hosted OCR worker configured in `PageForgeApi.java`.

The Cloudflare Worker in `cloudflare/` provides single-page OCR, two-page batch OCR and an OCR.space backup route. Provider credentials are stored as Worker secrets, not in the Android source.

## AI service

The Vercel API in `api/` provides the hosted AI endpoints. The shared request and response helpers live in `lib/ai.js`. The Android app calls the configured PageForge API address for document questions.

Server-side credentials must remain in the hosting provider's secret store. They must never be added to Android resources, source code or the APK.

## Data flow and privacy

Documents are selected by the user through Android's document picker or captured through an explicitly started screen-capture session. Files and exports are stored on the device. Only content needed for a hosted OCR or AI request is sent to the relevant service.

PageForge must not attempt to bypass DRM, subscriptions, secure-screen protections or other access controls.
