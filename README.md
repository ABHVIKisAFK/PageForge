# PageForge

**A local-first document studio for combining page images, converting PDFs and extracting editable text.**

PageForge runs on Android through Termux and on desktop Python. It processes files you supply. OCR runs locally through Tesseract; no cloud OCR account or AI API key is required.

The Python import package remains `scribd2text` for backwards compatibility. The product name and new commands are `pageforge`.

## What PageForge does

| Workflow | Input | Output | Result |
|---|---|---|---|
| Image to PDF | PNG, JPG, TIFF, BMP or WebP images | PDF | Original image appearance, one image per page |
| OCR image pages | One image or ordered image folder | DOCX, searchable PDF, TXT or JSON | Extracted text and page order |
| PDF conversion | Text PDFs or scanned PDFs | DOCX, searchable PDF, TXT or JSON | Embedded text or OCR text |
| Page-text import | Page-based JSON you may use | DOCX, PDF, TXT or JSON | Supplied text and page boundaries |
| Saved HTML import | Local HTML file | DOCX, PDF, TXT or JSON | Visible semantic text |

### Image-preserving PDF vs searchable PDF

- **Image-preserving PDF** embeds original images as PDF pages. It does not run OCR and its text is not selectable.
- **Searchable-text PDF** exports extracted text into a clean document. OCR is used for scanned pages when available.

## Install

### Android / Termux

```bash
pkg update -y
pkg install -y git termux-tools
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
termux-setup-storage
bash install_termux.sh
```

If the GitHub repository is private, authenticate with an account that has access before cloning. Never put passwords or personal access tokens in clone URLs.

### Desktop

Python 3.10 or newer:

```bash
python -m pip install -e ".[ocr,web]"
```

For development:

```bash
python -m pip install -e ".[ocr,web,dev]"
python -m pytest -q
```

Tesseract must also be installed on the operating system for OCR. Check language packs with `tesseract --list-langs`. Common codes are `eng`, `hin` and `eng+hin`.

## Web interface

Run `pageforge-web`, then open http://127.0.0.1:8765 on the same device.

1. Select one PDF, one image, a page-text JSON file, or multiple page images.
2. For multiple images, select them in the order they should appear.
3. Choose the output format.
4. Convert and download the result.

The web interface accepts local uploads only. It binds to loopback, limits uploads to 100 MB, and removes per-job uploads after processing. Generated outputs are saved under PageForge.

## Command line

Convert one PDF or image:

```bash
pageforge extract ./scan.pdf --format docx
pageforge extract ./photo.png --format txt --lang eng
```

Combine a folder of images into a visual PDF without OCR:

```bash
pageforge images-to-pdf ./pages --output ./pages.pdf
```

OCR an image folder (natural filename order):

```bash
pageforge visual extract ./pages --format docx
```

Inspect and batch convert:

```bash
pageforge inspect ./document.pdf
pageforge doctor
pageforge batch ./documents --format docx --recursive --resume
```

Import local files:

```bash
pageforge import-pages ./pages.json --format pdf
pageforge import-html ./saved-page.html --format docx
```

The CLI also accepts direct public HTTPS PDF links. URL downloads are size-limited and checked against public IP addresses. The web interface does not fetch remote URLs.

## Output locations

On Termux: `~/storage/downloads/PageForge/output`. On desktop, the web interface uses `~/PageForge/output`; CLI commands accept explicit output paths.

## Project layout

```text
scribd2text/       Python package retained for import compatibility
  engine/          PDF, image, OCR, page-sequence and quality logic
  exporters/       PDF, image-PDF, DOCX, TXT and JSON writers
  cli.py           PageForge CLI
  web.py           Local-only browser interface
tests/             Automated regression tests
docs/              Architecture and troubleshooting
android-overlay/   Archived experimental companion; not required
```

## Permissions and privacy

Use PageForge with files you own or are authorised to reproduce. Technical access does not automatically grant permission to copy a document. PageForge does not bypass DRM, subscriptions, secure-screen protections or access controls, and does not automate collection from third-party document viewers.

## Troubleshooting

- **PDF has no selectable text:** you chose image-preserving PDF. Choose searchable PDF, DOCX or TXT for OCR.
- **OCR is blank:** confirm Tesseract and the selected language data are installed.
- **Page order is wrong:** reselect web uploads in the intended order. For CLI folders, use names such as `page_001.png`.
- **Web interface does not open:** confirm the server is running and visit `127.0.0.1:8765` on the same device.

See [Architecture](docs/ARCHITECTURE.md) and [Troubleshooting](docs/TROUBLESHOOTING.md). Run checks with `python -m compileall -q scribd2text` and `python -m pytest -q`.
