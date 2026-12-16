# Scribd2Text

**Local-first OCR and document conversion for Android (Termux) and desktop.**

Scribd2Text converts documents you supply into editable Word files, PDFs, plain text or structured JSON. Processing runs locally. The project does not require an AI API key, cloud OCR service, or remote document-processing account.

## Features

- Extract selectable text from local PDFs.
- OCR scanned PDFs and image files with Tesseract.
- Combine multiple page images into one ordered document.
- Detect byte-identical duplicate page images before OCR.
- Import approved page-by-page text from JSON.
- Export to DOCX, PDF, TXT or JSON.
- Inspect empty pages and low-confidence OCR results.
- Batch-convert folders and resume interrupted jobs.
- Use the optional local web interface from a phone or desktop browser.

The web interface binds to `127.0.0.1` only. Uploaded files are processed on-device and temporary source copies are removed after conversion. Generated files are stored in `~/storage/downloads/Scribd2Text/output` when Termux shared storage is available.

## Android installation (Termux)

Install the current Termux app, then run:

```bash
pkg update -y
pkg install -y git
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
bash install_termux.sh
termux-setup-storage
```

If you already cloned the repository:

```bash
cd ~/Scribd2text
git pull
bash install_termux.sh
termux-setup-storage
```

## Start the local page

```bash
scribd2text-web
```

Open `http://127.0.0.1:8765` in your browser.

The page supports:
- One local PDF, image or approved page-text JSON file.
- Multiple image files, treated as sequential pages.
- A direct HTTPS PDF file URL.

For multi-image uploads, the selection order is used to create a deterministic page sequence. If filenames contain page numbers, keep them in the intended order when selecting. Duplicate image files are rejected rather than silently repeated.

## Command line

### Extract a PDF or image

```bash
scribd2text extract ~/storage/downloads/notes.pdf --format docx
scribd2text extract ./scan.png --format pdf --lang eng
```

Supported formats: `txt`, `docx`, `pdf`, `json`.

### OCR a folder of page images

Name files in page order, such as `page_001.png`, `page_002.png`:

```bash
scribd2text visual extract ./pages --format docx
```

### Inspect extraction quality

```bash
scribd2text inspect ./notes.pdf
```

### Batch convert a folder

```bash
scribd2text batch ./documents --format docx --recursive --resume
```

### Import an approved page-text JSON export

```bash
scribd2text import-pages ./pages.json --format pdf
```

### Check the environment

```bash
scribd2text doctor
```

## Desktop installation

Python 3.10 or newer is required.

```bash
python -m pip install -e ".[ocr,web]"
```

## OCR languages

Install the corresponding Tesseract language data on your platform. Common language codes include:

- `eng` — English
- `hin` — Hindi
- `eng+hin` — English and Hindi together

Check the installed language packs with:

```bash
tesseract --list-langs
```

## Page order and quality

- PDF page order follows the source PDF.
- Image-folder order is natural filename order (`page_2` comes before `page_10`).
- Multi-file browser uploads use the selected order.
- Identical image files are detected with SHA-256 and rejected as duplicates.
- OCR confidence is reported where Tesseract provides it. Low confidence means the output should be checked against the source.

Scribd2Text extracts text; it does not promise to reproduce the exact original typography, page layout, diagrams or images.

## Important usage limits

Use the software with documents you own or are authorised to reproduce. A page being visible or screenshot-able does not automatically grant permission to make a complete copy. Scribd2Text does not bypass subscriptions, DRM, viewer restrictions, or other access controls, and it does not automate collection from third-party document viewers.

## Output folders

- Termux: `~/storage/downloads/Scribd2Text/output`
- Desktop CLI default: `./output`
- Web uploads and temporary files: stored under the Scribd2Text working folder and cleaned after processing.

## Development

Run tests with:

```bash
python -m pytest -q
```

