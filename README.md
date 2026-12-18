# PageForge

**A local-first document studio for PDF conversion, page capture, OCR and on-device AI.** PageForge processes documents on your phone or computer. The Android OCR and AI reader do not send document text to a remote service.

## Features

- Capture visible pages from an authorised viewer using Android MediaProjection, with optional accessibility-based automatic scrolling.
- Split a local PDF into ordered PNG or JPEG page images in the Android app and optionally rebuild a visual PDF.
- OCR PDFs and images into searchable PDFs, Word documents, text files or JSON.
- Extract existing text from ordinary PDFs.
- Search shared storage and batch-convert folders with the Python/Termux toolkit.
- Use the Android Local AI Reader for document Q&A, explanations, summaries, key points and study quizzes with a compatible local language model.
- Fall back to a page-aware passage finder when no model is loaded.

## Android app

The native Android app has five tabs: Home, Capture, OCR, Reader and Settings.

- **Capture:** user-started screen capture with Android's MediaProjection consent, floating Extract/Stop controls and optional automatic scrolling.
- **OCR:** import PDFs or images and extract text locally with ML Kit. The current recognizer is for Latin text; handwriting and non-Latin scripts may need correction.
- **Reader:** run a small language model locally through LiteRT-LM. Model files are imported by the user and stored in app-private storage. No cloud API key or server is used.
- **PDF converter:** render local PDF pages to ordered images and optionally rebuild a visual PDF.
- **Settings:** appearance, font, permissions and repository information.

### Enable on-device AI

1. Download the Qwen2 0.5B Instruct LiteRT-LM model (about 647 MB) from the [official LiteRT Community model page](https://huggingface.co/litert-community/Qwen2-0.5B-Instruct). The model is Apache-2.0 licensed.
2. Save the `.litertlm` file to Downloads.
3. Open PageForge → Reader → **Import model** and select the file.
4. PageForge copies it into app-private storage and loads it using the CPU backend.

The model is not bundled in the APK, so the app download stays small. Importing the model is a one-time step. The app does not need the Android INTERNET permission for OCR or AI inference. The first model load can take several seconds and generation speed depends on the phone's CPU and available RAM.

The AI reader supports:
- document questions using retrieved OCR passages and page labels;
- explanations grounded in supplied document excerpts;
- summaries and key-point lists;
- study quizzes with answer keys.

The model is small, so responses can be less capable than a hosted large model. Long documents are supplied in excerpts or limited context windows. Check answers against the cited original pages.

Build the debug APK from the repository root:

```bash
gradle -p android-capture assembleDebug
```

The APK is created at `android-capture/app/build/outputs/apk/debug/app-debug.apk`. See [Android app instructions](android-capture/README.md).

## Install the Python/Termux toolkit

Use the current Termux app from a trusted source such as F-Droid or the official Termux GitHub releases. In Termux:

```bash
pkg update -y
pkg install -y git python
git clone https://github.com/ABHVIKisAFK/PageForge.git
cd PageForge
termux-setup-storage
bash install_termux.sh
pageforge
```

Generated files are saved in `~/storage/downloads/PageForge/`.

## Desktop installation

Requires Python 3.10 or newer and Tesseract for OCR.

```bash
git clone https://github.com/ABHVIKisAFK/PageForge.git
cd PageForge
python -m pip install -e ".[ocr]"
pageforge
```

## Command-line examples

```bash
pageforge extract ./document.pdf --format docx
pageforge extract ./photo.jpg --format txt
pageforge images-to-pdf ./pages --output ./pages.pdf
pageforge visual extract ./pages --format docx
pageforge batch ./documents --format docx --recursive --resume
pageforge doctor
```

## Security, permissions and Play Protect

PageForge does not disable, evade or interfere with Google Play Protect. Android may recommend a scan when an APK is installed from outside Google Play; allow the scan. A Play Protect warning cannot be reliably prevented by changing APK labels or signatures.

The Android app uses:
- **MediaProjection:** Android's own confirmation before each screen-capture session.
- **Accessibility:** only to dispatch user-requested scroll gestures and observe scroll-event types. The service cannot retrieve window content.
- **Display over other apps:** only for the visible floating capture controls.
- **Notifications and foreground services:** to show capture status and provide a persistent Stop control.

The Android app does not request the INTERNET permission in this build. The local model is imported through Android's file picker. If Play Protect still flags a correctly built release, review the warning and dependency tree, then use Google's official [Play Protect developer guidance and appeal process](https://developers.google.com/android/play-protect/warning-dev-guidance).

Use only documents you own or are authorised to reproduce. PageForge does not bypass DRM, subscriptions, secure-screen protections or access controls.

## Troubleshooting

- **No files appear in Termux search:** run `termux-setup-storage`, grant Android storage permission, then restart Termux.
- **OCR output is blank:** run `pageforge doctor` and check that Tesseract and the correct language pack are installed.
- **PDF has no selectable text:** choose searchable PDF instead of image-preserving PDF.
- **Model import fails:** confirm the file ends in `.litertlm` and has fully downloaded.
- **Model loads but responds slowly:** close other apps and use shorter questions. Local generation is CPU-intensive.
- **No answer found:** try a more specific question or check the original page. AI answers can be wrong.

See [Troubleshooting](docs/TROUBLESHOOTING.md) and [Architecture](docs/ARCHITECTURE.md).
