# PageForge

**A local-first document tool for turning images and PDFs into PDFs, editable documents and extracted text.**

PageForge runs directly in the Termux terminal on Android or in a desktop terminal. Its built-in search screen needs no browser, floating-window app, cloud account or AI API key. OCR runs locally using Tesseract.

## What it can do

- Split an authorised local PDF into one ordered PNG or JPEG image per page.
- Choose render resolution (72–600 DPI) and JPEG quality (1–100).
- Combine multiple page images into one PDF while preserving their original appearance.
- OCR images and scanned PDFs into searchable PDFs, Word documents, text files or JSON.
- Extract existing text from ordinary PDFs.
- Search your phone's shared storage for PDFs and images from the terminal.
- Batch-convert folders of local files.

**Two PDF conversion directions:** PDF snap-page rendering exports every PDF page as an individual image. Image-to-PDF combines ordered images back into a visual PDF. Searchable PDF runs OCR and creates selectable text.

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
# Render each PDF page as an individual PNG (default 180 DPI)
pageforge pdf-to-images ./document.pdf --output-dir ./document_pages

# Render JPEG page images with a chosen resolution and quality
pageforge pdf-to-images ./document.pdf --format jpg --dpi 240 --quality 88

# Combine the rendered page images back into a visual PDF
pageforge images-to-pdf ./document_pages --output ./document_visual.pdf

# Extract a PDF into a Word document
pageforge extract ./document.pdf --format docx

# Convert one image to text
pageforge extract ./photo.jpg --format txt

# Combine multiple page images into one visual PDF (no OCR)
pageforge images-to-pdf ./pages --output ./pages.pdf

# OCR a folder of page images
pageforge visual extract ./pages --format docx

# Convert a folder of documents
pageforge batch ./documents --format docx --recursive --resume

# Check whether required components are installed
pageforge doctor
```

The PDF snap-page renderer processes one page at a time, preserves the PDF's page order and rotation, and refuses to overwrite existing image files. Higher DPI creates larger images. JPEG quality applies only to JPEG output.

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
- **PDF page rendering says files already exist:** choose a new output directory or move the existing images first. PageForge will not silently overwrite them.
- **Rendered images are too large:** reduce DPI. For JPEG output, lower the quality value to reduce file size.
- **The optional web interface does not start:** install the optional dependency with `python -m pip install '.[web]'`, then run `pageforge-web`. The web interface is optional; the built-in terminal search screen does not need it.
- **Installer cannot find a package:** run `termux-change-repo`, choose a working mirror, then rerun `bash install_termux.sh`.
- **The search interface does not start:** run `cd ~/PageForge` and then `pageforge`.

See [Troubleshooting](docs/TROUBLESHOOTING.md) and [Architecture](docs/ARCHITECTURE.md).
