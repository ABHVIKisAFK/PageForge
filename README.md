# PageForge

**A private, local-first toolkit for turning page images and documents into organised PDFs and editable text.**

PageForge runs on Android through Termux and on desktop Python. It processes files you provide on your device. No cloud OCR account or AI API key is required.

> The Python distribution and command remain named `scribd2text` for backwards compatibility. The product-facing name is PageForge.

## What it does

| Workflow | Input | Output | What is preserved |
|---|---|---|---|
| Image to PDF | One or more PNG, JPG, TIFF, BMP or WebP images | PDF | Original page appearance |
| Image to text | One image or an ordered image sequence | DOCX, searchable PDF, TXT or JSON | OCR text and page order |
| PDF conversion | Text PDFs or scanned PDFs | DOCX, searchable PDF, TXT or JSON | Extracted text and page order |
| Page-text import | Approved page-based JSON | DOCX, PDF, TXT or JSON | Page boundaries and supplied text |

### Two different kinds of PDF

- **PDF · preserve original images** places each source image on its own PDF page. It does not run OCR, and the resulting pages are image-based rather than selectable text.
- **PDF · searchable text** exports extracted text into a clean document. OCR is used for scanned pages when available.

Choose the first when visual fidelity matters. Choose the second when you need searchable or editable text.

## Features

- Batch image-to-PDF conversion without requiring OCR.
- OCR for images and scanned PDF pages using Tesseract.
- Natural filename ordering (`page_2` before `page_10`) for image folders.
- Multi-image uploads with selection order preserved.
- DOCX, searchable PDF, TXT and structured JSON exports.
- Duplicate-page checks and page-level extraction metadata.
- Local-only web interface bound to `127.0.0.1`.
- CLI tools for individual files, image folders, inspection and batch jobs.
- Optional Android companion code for local device integration.

## Quick start

### Android (Termux)

Install the current Termux app, then:

```bash
pkg update -y
pkg install -y git termux-tools
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
termux-setup-storage
bash install_termux.sh
```

If the repository is private, authenticate with an account that has access before cloning. Do not put a GitHub password or personal access token in a clone URL.

### Desktop

Python 3.10 or newer is required.

```bash
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
python -m pip install -e ".[ocr,web]"
```

For development and tests:

```bash
python -m pip install -e ".[ocr,web,dev]"
python -m pytest -q
```

Tesseract must also be installed on the system for OCR. Install the language data you need and verify it with:

```bash
tesseract --list-langs
```

Common language codes are `eng`, `hin`, and `eng+hin`.

## Web interface

Start the local interface:

```bash
scribd2text-web
```

Open [http://127.0.0.1:8765](http://127.0.0.1:8765) on the same device.

1. Select a PDF, one image, or multiple page images.
2. For multiple images, select them in the order you want them to appear.
3. Choose an output:
   - **PDF · preserve original images** for a visual copy of the source images.
   - **PDF · searchable text**, **Word**, **Plain text**, or **JSON** for OCR/text output.
4. Start conversion and save the generated file.

The web interface is intended for local files. It binds to loopback only and does not expose a public upload service. Temporary upload copies are removed after processing. Generated files are stored in the PageForge output folder.

## Command line

### Convert a PDF or image

```bash
scribd2text extract ./scan.pdf --format docx
scribd2text extract ./photo.png --format txt --lang eng
```

Supported text outputs: `txt`, `docx`, `pdf`, `json`.

### Combine an image folder into a visual PDF

This preserves the original images and does not require OCR:

```bash
scribd2text images-to-pdf ./pages --output ./pages.pdf
```

### OCR an image folder

Use filenames such as `page_1.png`, `page_2.png`, `page_10.png`:

```bash
scribd2text visual extract ./pages --format docx
```

Image-folder processing uses natural filename order.

### Inspect a document

```bash
scribd2text inspect ./document.pdf
scribd2text doctor
```

### Batch convert a folder

```bash
scribd2text batch ./documents --format docx --recursive --resume
```

### Import approved page-text JSON

```bash
scribd2text import-pages ./pages.json --format pdf
```

## Output locations

On Termux, generated files are stored under:

```text
~/storage/downloads/Scribd2Text/output
```

On desktop, use the output path supported by the selected CLI command or the local web interface.

## Project layout

```text
scribd2text/
  engine/       PDF, image, OCR, page-sequence and quality logic
  exporters/    PDF, image-PDF, DOCX, TXT and JSON writers
  cli.py        Command-line interface
  web.py        Local browser interface
android-overlay/ Native Android companion
tests/          Automated regression tests
docs/           Setup and development notes
```

## Safety and permissions

Use PageForge with files you own or are authorised to reproduce. A page being visible or technically accessible does not automatically grant permission to make a copy. The project does not bypass DRM, subscriptions, secure-screen protections, or access controls, and it is not intended to automate collection from third-party document viewers.

## Troubleshooting

- **PDF opens but text cannot be selected:** you likely created an image-preserving PDF. Choose searchable PDF or DOCX to run OCR.
- **OCR output is empty:** confirm Tesseract is installed and that the selected language data is available.
- **Pages are in the wrong order:** for the web interface, reselect files in the intended order. For CLI folders, use numbered filenames such as `page_001.png`.
- **A page is missing:** check that the image opens normally and uses a supported format.
- **Web interface is unreachable:** confirm the local server is running and open `127.0.0.1:8765` on the same device.

## Development

See [Architecture](docs/ARCHITECTURE.md) for module responsibilities and [Troubleshooting](docs/TROUBLESHOOTING.md) for common issues.


Run the test suite:

```bash
python -m compileall -q scribd2text
python -m pytest -q
```

Contributions should include regression tests for changed behaviour. Keep image preservation separate from OCR so that making a visual PDF does not require OCR dependencies.
