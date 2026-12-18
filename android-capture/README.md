# PageForge for Android

PageForge 0.3.2 is a standalone Android document workspace with Home, Capture, OCR, Local Reader and Settings tabs. It combines viewer capture, local PDF conversion, on-device OCR and offline document passage search.

Both document workflows save locally. A failure in viewer capture does not affect the PDF converter.

## 1. Automatic viewer capture

The viewer workflow uses Android's official MediaProjection API and AccessibilityService gesture dispatch.

- Android shows its own screen-capture consent prompt before each capture session.
- The floating PageForge pill has explicit Extract and Stop controls.
- Capture does not start when the app opens or when the pill is enabled.
- Automatic scrolling sends a swipe, waits for the gesture to finish, then waits for the view to settle.
- PageForge listens for Android scroll events as evidence that the viewer reported movement.
- If the viewer does not report scroll events after two attempts, automatic scrolling pauses. Missing events are not treated as proof that the document ended.
- Identical captured frames are skipped.
- Secure windows may appear blank or black. PageForge does not bypass secure-screen protections, DRM, subscriptions or other access controls.

Captured PNGs are saved in `Pictures/PageForge/Captures/<session>/`. When you tap Stop, PageForge combines captured images in capture order into a visual PDF in `Documents/PageForge/`.

## 2. OCR and Local Reader

- **OCR:** import a PDF or image through Android's document picker. ML Kit recognises text locally on the device and labels PDF pages as `[Page N]`. The current recognizer is for Latin text. Handwriting quality varies; check and correct extracted text when accuracy matters. PDFs are limited to the first 40 pages per OCR run.
- **Local Reader:** ask a question about the latest OCR result. PageForge ranks matching sentences using keyword overlap and returns the original OCR sentences with their page labels. All ranking happens on-device.

The Local Reader is deliberately not described as a generative AI model. It cannot explain concepts beyond the text, combine facts creatively or reliably understand paraphrases. If it cannot find a match, it says so instead of inventing an answer. No Cloudflare Worker, Render service, Groq key, account or network request is used.

## 3. PDF snap-page converter

Use this when you already have the PDF on your device. It reads the selected PDF directly through Android's document picker and does not interact with another app.

- Import a PDF using Android's file picker.
- Render every PDF page into a separate PNG or JPEG.
- Preserve source page order and page orientation.
- Choose PNG or JPEG and a supported resolution.
- Optionally create a visual PDF from the rendered images.
- Render pages sequentially to keep memory use bounded.
- If rendering fails, partial outputs from that job are removed.

The original PDF is not modified. The visual PDF preserves rendered appearance; it does not retain the original PDF's vector objects or selectable text.

## Saved files

The in-app Saved files library lists PDFs in `Documents/PageForge/` and page images in `Pictures/PageForge/`.

## Build

From the repository root:

```bash
gradle -p android-capture assembleDebug
```

The APK is written to:

```text
android-capture/app/build/outputs/apk/debug/app-debug.apk
```

## Release signing and Play Protect

The CI debug APK is for development/testing and may receive stronger warnings when sideloaded. Do not disable Play Protect. A release signature does not guarantee that Play Protect will suppress warnings; Google Play internal testing is the preferred distribution route.

## Permissions

- **Screen capture:** Android's MediaProjection consent prompt, shown for each session.
- **Display over other apps:** needed for the floating Extract/Stop controls.
- **Accessibility:** used only to dispatch user-requested scroll gestures and observe scroll-event types.
- **Notifications:** used for capture controls and status messages.

The OCR and Local Reader features do not need network access.

## Compatibility and limits

- Android 10 (API 29) or newer.
- Secure/blackout screens cannot be captured.
- Password-protected PDFs that Android cannot open are not converted.
- Very high-resolution pages can require substantial storage.
- Only process documents you own or are authorised to reproduce.
