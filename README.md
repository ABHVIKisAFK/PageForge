# PageForge

**A local-first document studio for PDF conversion, page capture and OCR.** PageForge processes documents on-device. OCR and the document reader work offline; no AI API key or external AI account is required.

PageForge includes a native Android app for viewer capture and direct PDF page conversion, plus a Python/Termux and desktop toolkit for local document processing. OCR runs locally using ML Kit on Android or Tesseract in the Python toolkit.

## What it can do

- Capture visible pages from an authorised viewer using Android MediaProjection, with optional accessibility-based automatic scrolling.
- Split an existing local PDF into ordered PNG or JPEG page images in the Android app.
- Optionally rebuild the rendered images into a visual PDF.
- Combine multiple page images into one PDF while preserving their original appearance.
- OCR images and scanned PDFs into searchable PDFs, Word documents, text files or JSON.
- Extract existing text from ordinary PDFs.
- Search your phone's shared storage for PDFs and images from the terminal.
- Batch-convert folders of local files.
- Search OCR text with an offline, page-aware passage finder.

## Native Android app

The Android app is a standalone document workspace with five top-level tabs: Home, Capture, OCR, AI and Settings.

- **Home:** guided getting-started steps and shortcuts to each tool.
- **Capture:** capture pages from a viewer you can access normally, with Android's screen-capture consent and built-in scrolling controls.
- **OCR:** import PDFs or images and extract text locally on-device with ML Kit. OCR currently uses its Latin recognizer; handwriting and non-Latin scripts may need correction or are not supported reliably.
- **Local Reader:** ask questions about extracted document text. PageForge ranks matching sentences locally and returns verbatim excerpts with page labels. It does not invent answers or require a server.
- **PDF converter:** render local PDF pages to images and optionally rebuild a visual PDF.
- **Settings:** change light/dark appearance, text size, permissions, and open the GitHub repository.

**Privacy:** Android OCR and the Local Reader run on-device. Document text and questions are not sent to a server. The app does not need an AI API key or internet permission for these features.

Build the debug APK from the repository root:

```bash
gradle -p android-capture assembleDebug
```

The APK is created at `android-capture/app/build/outputs/apk/debug/app-debug.apk`. See [Android app instructions](android-capture/README.md) for setup, permissions, storage locations and limitations.

## Install on Android (Termux)

Use the current Termux app from a trusted source such as F-Droid or the official Termux GitHub releases. Open Termux and paste this whole block:

```bash
pkg update -y
pkg install -y git python
git clone https://github.com/ABHVIKisAFK/PageForge.git
cd PageForge
termux-setup-storage
bash install_termux.sh
```

If Android asks for storage permission, allow it so PageForge can find files in shared storage. The installer may take a few minutes.

When it says installation is complete, start PageForge:

```bash
pageforge
```

Generated files are saved in `~/storage/downloads/PageForge/` on Termux.

## Desktop installation

Requires Python 3.10 or newer and Tesseract for OCR.

```bash
git clone https://github.com/ABHVIKisAFK/PageForge.git
cd PageForge
python -m pip install -e ".[ocr]"
pageforge
```

Install Tesseract separately using your operating system's package manager.

## Command-line examples

```bash
pageforge extract ./document.pdf --format docx
pageforge extract ./photo.jpg --format txt
pageforge images-to-pdf ./pages --output ./pages.pdf
pageforge visual extract ./pages --format docx
pageforge batch ./documents --format docx --recursive --resume
pageforge doctor
```

## Privacy and permissions

Files are processed locally on your device. Use only documents you own or are authorised to reproduce. PageForge does not bypass DRM, subscriptions, secure-screen protections or access controls.

## Troubleshooting

- **No files appear in Termux search:** run `termux-setup-storage`, grant Android storage permission, then restart Termux.
- **OCR output is blank:** run `pageforge doctor` and check that Tesseract and the correct language pack are installed.
- **PDF has no selectable text:** choose searchable PDF instead of image-preserving PDF.
- **The Android Local Reader finds no useful passage:** try a more specific term that appears in the document. The feature retrieves existing OCR sentences; it is not a generative chatbot.

See [Troubleshooting](docs/TROUBLESHOOTING.md) and [Architecture](docs/ARCHITECTURE.md).
