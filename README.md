# PageForge

**A local-first document studio for PDF conversion, page capture and OCR.**

PageForge includes a native Android app for viewer capture and direct PDF page conversion, plus a Python/Termux and desktop toolkit for local document processing. Files stay on-device; OCR runs locally using Tesseract.

## What it can do

- Capture visible pages from an authorised viewer using Android MediaProjection, with optional accessibility-based automatic scrolling.
- Split an existing local PDF into ordered PNG or JPEG page images in the Android app.
- Optionally rebuild the rendered images into a visual PDF.
- Combine multiple page images into one PDF while preserving their original appearance.
- OCR images and scanned PDFs into searchable PDFs, Word documents, text files or JSON. The Android app improves scanned-page contrast locally and offers opt-in cloud vision OCR for handwriting.
- Extract existing text from ordinary PDFs.
- Search your phone's shared storage for PDFs and images from the terminal.
- Batch-convert folders of local files.

**Two PDF modes:** image-preserving PDF keeps the original page appearance but does not have selectable text. Searchable PDF runs OCR and creates selectable text.

## Native Android app

The Android app is a standalone document workspace with five top-level tabs: Home, Capture, OCR, AI and Settings.

- **Home:** guided getting-started steps and shortcuts to each tool.
- **Capture:** capture pages from a viewer you can access normally, with Android's screen-capture consent and built-in scrolling controls.
- **OCR:** import PDFs or images and extract text locally on-device with ML Kit. OCR currently uses its Latin recognizer; handwriting and non-Latin scripts may need correction or are not supported reliably.
- **AI Reader:** ask questions about extracted document text using Groq. The app sends relevant page-labelled excerpts to a Cloudflare Worker you deploy. The Groq API key stays server-side and is never bundled in the APK.
- **PDF converter:** render local PDF pages to images and optionally rebuild a visual PDF.
- **Settings:** change light/dark appearance, text size, permissions, and open the GitHub repository.

The OCR workflow works offline. The AI Reader requires internet access and your deployed Worker URL. The Android app does not require Termux or a separate Python installation.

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

**That's the main interface.** A search prompt appears inside Termux. Type part of a PDF or image filename, choose a result, then choose the output format. No browser or extra app is needed.

To start it again later, open Termux, go to the project folder and run:

```bash
cd ~/PageForge
pageforge
```

If you installed it in a different folder, use that folder instead.

## Optional: browser interface

The terminal interface is the default and does not need a browser. If you prefer a local webpage, install the optional web component:

```bash
python -m pip install '.[web]'
pageforge-web
```

Then open `http://127.0.0.1:8765` in a browser on the same device. This is optional; normal PageForge use does not require it.

## Desktop installation

Requires Python 3.10 or newer and Tesseract for OCR.

```bash
git clone https://github.com/ABHVIKisAFK/PageForge.git
cd PageForge
python -m pip install -e ".[ocr]"
pageforge
```

Install Tesseract separately using your operating system's package manager. Check OCR language packs with `tesseract --list-langs`. Common language codes include `eng` and `hin`.

## Command-line examples

You can also run a command directly without opening the search screen:

```bash
# Extract a PDF into a Word document
pageforge extract ./document.pdf --format docx

# Convert one image to text
pageforge extract ./photo.jpg --format txt

# Combine a folder of page images into a visual PDF (no OCR)
pageforge images-to-pdf ./pages --output ./pages.pdf

# OCR a folder of page images
pageforge visual extract ./pages --format docx

# Convert a folder of documents
pageforge batch ./documents --format docx --recursive --resume

# Check whether required components are installed
pageforge doctor
```

## Where files are saved

On Termux, generated files are saved in:

`~/storage/downloads/PageForge/`

On desktop, use the output path you provide or the default `output` folder.

## Supported input files

PDF, PNG, JPG/JPEG, TIFF, BMP and WebP. The terminal search screen looks for PDF and image files in the current folder, Termux shared storage and the Downloads folder.

## Privacy and permissions

Files are processed locally on your device. Use only documents you own or are authorised to reproduce. PageForge does not bypass DRM, subscriptions, secure-screen protections or access controls.

## Troubleshooting

- **No files appear in search:** run `termux-setup-storage`, grant Android storage permission, then restart Termux.
- **OCR output is blank:** run `pageforge doctor` and check that Tesseract and the correct language pack are installed.
- **PDF has no selectable text:** choose searchable PDF instead of image-preserving PDF.
- **Installer cannot find a package:** run `termux-change-repo`, choose a working mirror, then rerun `bash install_termux.sh`.
- **The search interface does not start:** run `cd ~/PageForge` and then `pageforge`.

See [Troubleshooting](docs/TROUBLESHOOTING.md) and [Architecture](docs/ARCHITECTURE.md).
