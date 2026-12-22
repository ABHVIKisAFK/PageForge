# PageForge architecture

PageForge is an Android-first document application. Document recognition and AI requests are handled locally or directly by providers selected and configured by the user.

## Android application

The app lives in `android-capture/` and is written in Java.

- `MainActivity.java` provides the main workspace and navigation.
- `CaptureService.java` manages user-started Android screen capture and captured page sessions.
- `AutoScrollAccessibilityService.java` dispatches requested scroll gestures and observes scroll events.
- `OcrActivity.java` manages document import, on-device or user-configured OCR, progress, recovery and exports.
- `ReconstructionActivity.java` and `TextPdfReconstructionActivity.java` handle reconstructed document presentation and export.
- `AiReaderActivity.java` provides document question answering through a provider configured by the user.
- `PdfSnapPageActivity.java` renders local PDF pages into image files.
- `SavedFilesActivity.java` lists supported saved documents and page images.
- `PageForgeStyle.java` manages shared typography and appearance.

## OCR and AI providers

- On-device OCR uses ML Kit and does not require a network connection.
- Optional Gemini Vision, OCR.space and compatible vision providers are called directly by the Android app with the user's own API key.
- AI Reader calls the selected user's AI provider directly from the device.
- API keys are encrypted locally with Android Keystore and stored in app-private preferences.

PageForge does not operate a hosted OCR or AI API. The repository contains no PageForge server endpoints or provider secrets.

## Data flow and privacy

Documents are selected by the user through Android's document picker or captured through an explicitly started screen-capture session. Files and exports are stored on the device. Document content leaves the device only when the user selects an online BYOK provider and submits a request to that provider.

PageForge must not attempt to bypass DRM, subscriptions, secure-screen protections or other access controls.
