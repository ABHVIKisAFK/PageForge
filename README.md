# Scribd2Text

A Termux-friendly document extraction and conversion toolkit for files and pages you are authorised to access.

## v0.1.0 foundation
- Extract embedded text from PDFs.
- OCR scanned PDF pages and image files with Tesseract.
- Preserve page boundaries and report OCR warnings/confidence.
- Export to TXT, DOCX, PDF, and structured JSON.
- Conservative text cleanup that does not invent missing words.
- CLI designed for Android/Termux and desktop Python.

## Access rule
Scribd2Text processes local files and directly reachable public PDF files. It does not bypass paywalls, logins, DRM, download restrictions, or protected page viewers. If a page is not available through an authorised route, provide a file you are allowed to use or stop.

## Install (Termux)
```bash
pkg update
pkg install python tesseract
python -m pip install --upgrade pip
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
pip install -e ".[ocr,web,dev]"
```

For Hindi OCR, install the Tesseract Hindi language data available for your Termux package setup, then use `--lang hin`.

## Usage
```bash
scribd2text extract sample.pdf --format docx\nscribd2text extract https://example.org/public-file.pdf --format txt
scribd2text extract scan.pdf --format txt --lang eng
scribd2text extract page.jpg --format pdf
scribd2text extract sample.pdf --format json --output output/document.json\nscribd2text batch ./documents --format docx --recursive
```

Without OCR extras, digital PDFs still work. Scanned pages need both the Python OCR extra and the Tesseract system executable.

## Local browser interface\n\nStart the private, device-local web UI with:\n\n```bash\npython -m scribd2text.web\n```\n\nThen open `http://127.0.0.1:8765` on the same device. It binds to localhost only. Uploaded files are processed locally and removed after conversion; generated exports are kept in `~/Scribd2Text/output`.\n\n## Tests
```bash
pip install -e ".[dev]"
pytest
```

## Roadmap
- Local browser interface and batch queue.
- Resumeable jobs and richer layout reconstruction.
- Table/layout detection and document quality reports.
- Optional AI-assisted correction with uncertain text clearly flagged.
- More robust Termux installation checks.

AI correction is planned as an optional review layer, never as a source of fabricated text.
