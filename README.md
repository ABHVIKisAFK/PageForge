# PageForge

**A local-first document studio for PDF conversion, page capture and OCR.**

PageForge includes a native Android app for viewer capture and direct PDF page conversion, plus a Python/Termux and desktop toolkit for local document processing. Files stay on-device; OCR runs locally using Tesseract.

## What it can do

- Capture visible pages from an authorised viewer using Android MediaProjection, with optional accessibility-based automatic scrolling.
- Split an existing local PDF into ordered PNG or JPEG page images in the Android app.
- Optionally rebuild the rendered images into a visual PDF.
- Combine multiple page images into one PDF while preserving their original appearance.
- OCR images and scanned PDFs into searchable PDFs, Word documents, text files or JSON.
- Extract existing text from ordinary PDFs.
- Search your phone's shared storage for PDFs and images from the terminal.
- Batch-convert folders of local files.

**Two PDF modes:** image-preserving PDF keeps the original page appearance but does not have selectable text. Searchable PDF runs OCR and creates selectable text.

## Native Android app

The Android app is a standalone document workspace with five top-level tabs: Home, Capture, OCR, AI and Settings.

- **Home:** guided getting-started steps and shortcuts to each tool.
- **Capture:** capture pages from a viewer you can access normally, with Android's screen-capture consent and built-in scrolling controls.
- **OCR:** import PDFs or images and extract text locally on-device with ML Kit. On-device OCR uses the ML Kit Latin recognizer. The optional hosted AI OCR uses Groq vision for handwriting and textbook pages; accuracy varies and results should be checked.
- **AI Reader:** ask questions about extracted document text using Groq. The app sends relevant page-labelled excerpts to the PageForge AI API hosted on Vercel. The Groq API key stays server-side and is never bundled in the APK.
- **PDF converter:** render local PDF pages to images and optionally rebuild a visual PDF.
- **Settings:** change light/dark appearance, text size, permissions, and open the GitHub repository.

The OCR workflow works offline. The AI Reader and AI-assisted OCR require internet access and the hosted PageForge AI service. On-device OCR remains available as a fallback. The Android app does not require Termux or a separate Python installation.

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

See [Troubleshooting](docs/TROUBLESHOOTING.md), [Architecture](docs/ARCHITECTURE.md) and [Vercel AI setup](docs/VERCEL_AI_SETUP.md).


## Hosted AI setup

PageForge's AI backend is a Vercel serverless API. It exposes `/api/v1/ocr`, `/api/v1/chat` and `/api/health`. The Android app uses the built-in PageForge API address, so users do not paste endpoint URLs.

To deploy the backend once:

1. Import this GitHub repository into Vercel and set the project name to `pageforge-ai-api`.
2. In Vercel Project Settings → Environment Variables, add `GROQ_API_KEY` using the existing Groq API key. Keep it server-side; never add it to Android source or app settings.
3. Add `OCR_MODEL=qwen/qwen3.8-27b` and `GROQ_MODEL=openai/gpt-oss-20b` if you want to override the defaults.
4. Deploy the project. Vercel automatically redeploys when the connected branch is updated.

The app expects the project's production URL to be `https://pageforge-ai-api.vercel.app`. If Vercel assigns a different project URL, update `PageForgeApi.BASE_URL` before building the APK. The hosted API uses best-effort per-instance request throttling; it is not a substitute for a dedicated shared rate-limit service.
