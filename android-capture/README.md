# PageForge for Android

PageForge 0.3.0 is a standalone Android document workspace with Home, Capture, OCR, AI and Settings tabs. It combines viewer capture, local PDF conversion, on-device OCR and a Groq-powered document assistant.

Both workflows save locally. A failure in viewer capture does not affect the PDF converter.

## 1. Automatic viewer capture

The viewer workflow uses Android's official MediaProjection API and AccessibilityService gesture dispatch.

- Android shows its own screen-capture consent prompt before each capture session.
- The floating PageForge pill has explicit **Extract** and **Stop** controls.
- Capture does not start when the app opens or when the pill is enabled.
- Automatic scrolling sends an 800 ms swipe, waits for the gesture to finish, then waits for the view to settle.
- PageForge listens for Android `TYPE_VIEW_SCROLLED` events as evidence that the viewer reported movement.
- If the viewer does not report scroll events after two attempts, automatic scrolling pauses and displays a notification. **Missing events are not treated as proof that the document ended.** Continue manually or use the PDF snap-page converter.
- Identical captured frames are skipped.
- Secure windows may appear blank or black. PageForge does not bypass secure-screen protections, DRM, subscriptions or other access controls.

Captured PNGs are saved in `Pictures/PageForge/Captures/<session>/`. When you tap **Stop**, PageForge combines captured images in capture order into a visual PDF in `Documents/PageForge/`. If PDF creation fails, the original images remain available.

## 2. OCR and AI Reader

The 0.3.0 app adds two document workspaces:

- **OCR:** import a PDF or image through Android's document picker. ML Kit recognises printed text locally on the device and labels PDF pages as `[Page N]`. Page rendering uses a higher resolution with grayscale and contrast normalisation to improve scanned and photographed book pages. For handwriting, users can explicitly enable **Enhanced handwriting OCR**, which sends each page image over HTTPS to the PageForge Groq vision service. This is optional and is not fully on-device. Review and correct extracted text when accuracy matters. PDFs are limited to the first 40 pages per OCR run.
- **AI Reader:** ask questions about the latest OCR result. PageForge selects relevant page-labelled excerpts and sends them to your configured Cloudflare Worker, which calls Groq. The answer is instructed to cite page labels and say when the supplied excerpts do not contain the answer.

OCR itself works offline. AI requires an internet connection and a deployed Worker. The Groq API key belongs in the Cloudflare Worker secret store, never in the Android app or repository. See [the Worker deployment guide](../cloudflare-worker/README.md).

The five top-level tabs are Home, Capture, OCR, AI and Settings. Settings includes light/dark appearance, text-size preferences, Android permission shortcuts and a GitHub repository link. The display preferences are shared by the Home, OCR and AI screens.

## 2. PDF snap-page converter

Use this when you already have the PDF on your device. It reads the selected PDF directly through Android's document picker and does not interact with another app.

- Import a PDF using Android's file picker.
- Render every PDF page into a separate PNG or JPEG.
- Preserve source page order and page orientation.
- Choose PNG or JPEG.
- Choose 96, 144, 180, 240 or 300 DPI.
- Set JPEG quality from 1 to 100.
- Optionally create a visual PDF from the rendered images.
- Render pages sequentially to keep memory use bounded.
- If rendering fails, partial outputs from that job are removed.

Page images are saved in `Pictures/PageForge/Converted/<session>/`. The optional visual PDF is saved in `Documents/PageForge/Converted/`. The original PDF is not modified. The visual PDF preserves rendered appearance at the selected resolution; it does not retain the original PDF's vector objects or selectable text.

## Saved files

The in-app **Saved files** library lists PDFs in `Documents/PageForge/` and page images in `Pictures/PageForge/`, including both captured and converted pages. You can open or share each item.

## Build

From the repository root:

~~~bash
gradle -p android-capture assembleDebug
~~~

The APK is written to:

~~~text
android-capture/app/build/outputs/apk/debug/app-debug.apk
~~~

The GitHub Actions workflow also builds the debug APK and uploads it as a workflow artifact.


## Release signing and Play Protect

The CI debug APK is for development/testing and may receive stronger warnings when sideloaded. Do not disable Play Protect. To create a stable signed release APK and a Play Store-ready Android App Bundle, follow [the release signing guide](RELEASE_SIGNING.md). A release signature does not guarantee that Play Protect will suppress warnings; Google Play internal testing is the preferred distribution route.

## Use

### Convert a local PDF

1. Open PageForge.
2. Tap **Convert an existing PDF**.
3. Choose a PDF from Android's file picker.
4. Select PNG or JPEG, resolution and JPEG quality.
5. Optionally tick **Also create a visual PDF**.
6. Confirm that you own the PDF or are authorised to reproduce it.
7. Tap **Render page images**.
8. Find the images in Pictures/PageForge/Converted and any combined PDF in Documents/PageForge/Converted.

### Capture a viewer

1. Open PageForge and confirm that you own the document or have permission to reproduce it.
2. Tap **Set up automatic scrolling** and enable PageForge Auto Scroll in Android Accessibility settings.
3. Tap **Enable extraction tool** and grant display-over-other-apps permission if requested.
4. Open a document you can access normally.
5. Tap **Extract** on the floating PageForge pill and accept Android's screen-capture prompt.
6. PageForge captures visible pages and attempts automatic scrolling.
7. If the viewer does not report scroll events, automatic scrolling pauses and tells you that the document end is unknown. Continue manually if appropriate.
8. Tap **Stop** to combine captured pages into a PDF.

## Permissions

- **Screen capture:** Android's MediaProjection consent prompt, shown for each session.
- **Display over other apps:** needed for the floating Extract/Stop controls.
- **Accessibility:** used only to dispatch user-requested scroll gestures and observe scroll-event types. PageForge does not inspect or extract the other app's window content through Accessibility.
- **Notifications:** used for capture controls and status messages.

## Compatibility and limits

- Android 10 (API 29) or newer.
- Secure/blackout screens cannot be captured.
- Password-protected PDFs that Android cannot open are not converted.
- Very high-resolution pages can require substantial storage. Choose a lower DPI if the device runs low on memory or storage.
- Only process documents you own or are authorised to reproduce.
