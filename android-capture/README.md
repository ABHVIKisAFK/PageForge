# PageForge for Android

PageForge 0.3.3 is a standalone Android document workspace with Home, Capture, OCR, Reader and Settings tabs. It combines viewer capture, local PDF conversion, on-device OCR and an optional local language model.

## 1. Viewer capture

The viewer workflow uses Android's official MediaProjection API and AccessibilityService gesture dispatch.

- Android shows its own screen-capture consent prompt before each capture session.
- The floating PageForge pill has explicit Extract and Stop controls.
- Capture does not start when the app opens or when the pill is enabled.
- Automatic scrolling sends a gesture and waits for the viewer to report scroll movement.
- The AccessibilityService observes only window-state and scroll event types. It does not retrieve window content.
- Secure windows may appear blank or black. PageForge does not bypass secure-screen protections, DRM, subscriptions or other access controls.

Captured PNGs are saved in `Pictures/PageForge/Captures/<session>/`. Tapping Stop combines captured images in order into a visual PDF in `Documents/PageForge/`.

## 2. OCR

Import a PDF or image through Android's document picker. ML Kit recognises text locally and labels PDF pages as `[Page N]`. The current recognizer is for Latin text. Handwriting quality varies; verify important output. PDFs are limited to the first 40 pages per OCR run.

## 3. Local AI Reader

PageForge uses the LiteRT-LM Android runtime to run an imported `.litertlm` model locally.

### Recommended model

- Model: [Qwen2-0.5B-Instruct LiteRT-LM](https://huggingface.co/litert-community/Qwen2-0.5B-Instruct)
- File: `Qwen2_0.5B_Instruct.litertlm`
- Download size: about 647 MB
- Licence: Apache-2.0

### Setup

1. Download the model file from the model page above and save it to Downloads.
2. Open PageForge and choose Reader.
3. Tap **Import model** and select the downloaded `.litertlm` file.
4. PageForge copies it to app-private storage and loads it on the CPU.
5. Ask a question or use Summarise, Key points or Quiz me.

The model is not packaged inside the APK. This avoids a very large app download. The model file is copied once and remains in app-private storage until the app is uninstalled or its data is cleared.

### AI behaviour and limits

- Questions use matching OCR passages and page labels as context.
- Summaries and key-point extraction use a bounded excerpt of the OCR text. Very long documents may need to be processed in sections.
- Quiz generation creates questions and an answer key from the supplied text.
- The model is small and may make mistakes. Verify factual answers against the cited page.
- Without a model, the app still offers deterministic keyword-based passage search. It does not pretend that this fallback is generative AI.

No Groq, Cloudflare Worker, Render service, API key or remote inference request is configured. The app does not request Android's INTERNET permission for these features.

## 4. PDF snap-page converter

Use this when you already have the PDF on your device. It reads the selected PDF directly through Android's document picker.

- Render pages to PNG or JPEG in source order.
- Preserve page orientation.
- Optionally create a visual PDF from rendered images.
- Render sequentially to keep memory use bounded.
- The original PDF is not modified. A visual PDF preserves appearance but not the original vector objects or selectable text.

## 5. Play Protect and app permissions

Do not disable Play Protect or skip a scan. Android may ask to scan an APK installed from outside Google Play; that is a normal safety check.

PageForge uses sensitive Android capabilities for specific user-facing features:
- MediaProjection for a screen-capture session after Android's consent prompt.
- Accessibility only for user-requested scroll gestures and scroll-event observation. Window-content retrieval is disabled.
- Overlay permission for the visible Extract/Stop floating control.
- Notifications and foreground services to keep capture status visible and provide a Stop action.

These permissions can still trigger additional warnings on some devices. No app change can guarantee that Play Protect will never show a warning. If a release is incorrectly classified, review Google's [developer guidance](https://developers.google.com/android/play-protect/warning-dev-guidance) and use its appeal process.

## 6. Build

From the repository root:

```bash
gradle -p android-capture assembleDebug
```

APK output:

```text
android-capture/app/build/outputs/apk/debug/app-debug.apk
```

Release signing uses GitHub Actions secrets. Never commit a keystore or passwords.

## Compatibility

- Android 10 (API 29) or newer.
- A compatible `.litertlm` model file is required for generative AI.
- CPU inference is used for broad compatibility; speed depends on hardware and available RAM.
- Secure/blackout screens cannot be captured.
- Only process documents you own or are authorised to reproduce.
