# Scribd2Text

A Termux-friendly document extraction and conversion toolkit for files and pages you are authorised to access.

## v0.1.0 foundation
- Extract embedded text from PDFs.
- OCR scanned PDF pages and image files with Tesseract.
- Preserve page boundaries and report OCR warnings/confidence.
- Export to TXT, DOCX, PDF, and structured JSON.
- Conservative text cleanup that does not invent missing words.
- CLI with single-file extraction, quality inspection, recursive batch conversion and resumable batch jobs.
- Local-only browser interface with upload and export.
- Optional AI proofreading through an OpenAI-compatible provider, enabled only by an explicit flag.

## Access rule
Scribd2Text processes local files and directly reachable public PDF files. Direct URL downloads accept public HTTPS hosts only, reject private/local DNS addresses, and do not follow redirects. If a host redirects, use its final public HTTPS PDF URL directly. It does not bypass paywalls, logins, DRM, download restrictions, or protected page viewers. Scribd document-page URLs are not direct PDF files and are rejected; use an authorised export or a local copy you are allowed to access. If a page is not available through an authorised route, provide a file you are allowed to use or stop.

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
scribd2text extract sample.pdf --format docx
scribd2text extract https://example.org/public-file.pdf --format txt
scribd2text extract scan.pdf --format txt --lang eng
scribd2text extract page.jpg --format pdf
scribd2text extract sample.pdf --format json --output output/document.json
scribd2text inspect sample.pdf
scribd2text doctor
scribd2text batch ./documents --format docx --recursive
scribd2text batch ./documents --format docx --recursive --resume
```

Run `scribd2text doctor` to check the Python dependencies, optional web support, Tesseract installation and available OCR languages. Without OCR extras, digital PDFs still work. Scanned pages need both the Python OCR extra and the Tesseract system executable.

### Resumable batch jobs

Add `--resume` to a batch command to save a progress manifest in the output directory. Completed files are skipped on reruns when their size and modification timestamp are unchanged and the output still exists. Failed files are retried, and changed inputs are processed again. Keep the output directory and its `.scribd2text-batch.json` manifest together if you want to resume later. Do not edit the manifest manually.

## Local browser interface

Start the private, device-local web UI with:

```bash
python -m scribd2text.web
```

Then open `http://127.0.0.1:8765` on the same device. It binds to localhost only. Uploaded files are processed locally and removed after conversion; generated exports are kept in `~/Scribd2Text/output`.

## Tests
```bash
pip install -e ".[dev]"
pytest
```

## Remaining roadmap
- Richer layout reconstruction and table detection.
- Better progress reporting for very large batch jobs.
- More robust Termux installation checks and real-device testing.

AI correction is an optional, explicit opt-in proofreading layer. It sends page text to the configured provider, so only enable it for documents you are permitted to share. It never fills missing pages or silently replaces the source.

### Configure optional AI proofreading
Set credentials in your Termux shell (do not commit them to GitHub):
```bash
export SCRIBD2TEXT_AI_BASE_URL="https://api.groq.com/openai/v1"
export SCRIBD2TEXT_AI_API_KEY="your-provider-key"
export SCRIBD2TEXT_AI_MODEL="your-provider-model"
```
Then opt in per run:
```bash
scribd2text extract document.pdf --format docx --ai-correct
scribd2text batch ./documents --format txt --recursive --ai-correct
```
Without the flag, text is never sent to an AI provider. The adapter uses an OpenAI-compatible chat-completions endpoint and has a 12,000-character per-page limit.
