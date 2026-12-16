# Scribd2Text

Turn PDFs and scanned pages into text files you can actually use.

Scribd2Text is a small tool that reads PDFs and images, recognises text in scanned pages, and saves the result in the format you need. You can use it from the Termux command line or open its simple local web page in your browser.

It works with files on your device and direct links to public PDF files. It does **not** unlock paid Scribd documents or get around logins, download limits, DRM, or other access restrictions. If you have permission to download a document, download it through the service's normal download/export option first, then give that file to Scribd2Text.

## What it can do

- Pull selectable text out of regular PDFs.
- Read scanned PDFs and pictures using OCR.
- Save results as TXT, DOCX, PDF, or JSON.
- Rebuild a PDF from ordered page text supplied by an approved document-viewer test/export interface.
- Convert a whole folder of documents in one go.
- Pick up a batch job later without repeating files that have already finished.
- Check whether the required tools are installed.
- Offer an optional browser-based interface that stays on your device.
- Optionally proofread extracted text with an AI provider. This is off unless you turn it on.

## Install on Android with Termux

Follow the section for the way you downloaded the project. You only need to install the Termux packages once.

### 1. Prepare Termux

Open Termux and run:

```bash
pkg update && pkg upgrade
pkg install python git tesseract unzip
```

Give Termux access to your phone's shared storage. Run this command:

```bash
termux-setup-storage
```

Android will show a permission prompt. Tap **Allow**. You only need to do this once. If Android does not show a prompt, storage access may already be enabled.

### 2. Download the project

#### Option A: Download ZIP (recommended for private repositories)

1. Open the Scribd2Text repository page in your browser and sign in to an account that has access.
2. Tap **Code**, then **Download ZIP**.
3. Wait for the ZIP to finish downloading.
4. Return to Termux and run these commands one at a time:

```bash
cd ~/storage/downloads
ls
```

Check the filename shown by `ls`. For the standard GitHub download, continue with:

```bash
unzip Scribd2text-main.zip
cd Scribd2text-main
```

If your ZIP has a different name, replace `Scribd2text-main.zip` with the exact filename shown by `ls`. If the extracted folder has a different name, use that folder name in the `cd` command.

**Important:** Do not type the next command while Android is waiting for a storage permission answer. Tap **Allow** first, wait for the Termux prompt to return, and then enter the commands above. Also, do not run `cd` by itself: that takes you back to Termux's home folder.

#### Option B: Clone a public repository

If the repository is public, you can clone it directly:

```bash
cd ~
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
```

A private repository cannot be cloned anonymously. For command-line access to a private repository, configure an SSH key or a personal access token first. Never enter your normal GitHub account password at a Git prompt.

### 3. Install Scribd2Text

You must be inside the project folder (the folder containing `pyproject.toml`). Run the installer:

```bash
bash install_termux.sh
```

The installer detects Termux, installs Android-native dependencies with `pkg` (including PyMuPDF, Pillow, lxml, and Tesseract), installs the remaining Python packages, installs Scribd2Text in editable mode, and runs `scribd2text doctor`. It deliberately avoids asking pip to compile PyMuPDF, Pillow, or lxml from source on your phone.

If the installer reports a missing Termux package, update your package sources with `termux-change-repo`, then run the installer again.

If the `scribd2text` command is not found immediately after installation, close and reopen your Termux session, then try again.

### Install on desktop Linux, macOS, or Windows

Use a Python environment (preferably a virtual environment), then run:

```bash
python -m pip install -e ".[ocr,web]"
scribd2text doctor
```

## Your first document

If you have not already enabled Termux storage access, follow step 1 above. Put the PDF or image in your phone's Downloads folder, then run:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf
```

The result is saved in a folder named `output` inside the directory where you ran the command. By default, the output is a TXT file.

Choose a different format with `--format`:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf --format docx
scribd2text extract ~/storage/downloads/myfile.pdf --format pdf
scribd2text extract ~/storage/downloads/myfile.pdf --format json
```

You can also choose the exact output filename:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf --format docx --output result.docx
```

For a picture or scanned PDF, OCR is enabled by default. Tesseract must be installed. To read Hindi text, install the Hindi Tesseract language data supported by your Termux setup and add `--lang hin`.

## Rebuild a document from an approved page-text export

For authorised integration tests, Scribd2Text can turn page text returned by an approved source into a new PDF. The input is a JSON file with one text entry per page. It does not log in to Scribd, inspect protected viewer internals, capture restricted pages, or bypass download controls.

Example `pages.json`:

```json
{
  "title": "Example document",
  "source": "approved-test-export",
  "expected_page_count": 2,
  "pages": [
    {"number": 1, "text": "Text from page one."},
    {"number": 2, "text": "Text from page two."}
  ]
}
```

Run:

```bash
scribd2text import-pages pages.json --format pdf
```

The importer sorts pages, checks for missing or duplicate page numbers, verifies `expected_page_count` when supplied, and refuses incomplete sequences. On Android it saves by default to `~/storage/downloads/Scribd2Text/` when Termux storage is available. Use `--output` to choose another path.

This is the integration boundary for an official Scribd test/export API: that authorised component must supply the page text in this format.

## Connect Bowmark's Scribd MCP server

Scribd2Text can connect to Bowmark's remote Scribd MCP server for public-document search, metadata lookup, and document Q&A. The server endpoint is `https://api.bowmark.ai/mcp/site/scribd`. Bowmark documents this endpoint as a remote Streamable HTTP MCP server; its Scribd page says no Scribd API key is required for the MCP connection. Depending on your Bowmark account setup, the service may ask you to sign in.

The Termux installer installs the optional MCP client dependency. On desktop, install it with:

```bash
python -m pip install -e ".[bowmark]"
```

Commands:

```bash
scribd2text bowmark tools
scribd2text bowmark search "biology practice questions"
scribd2text bowmark inspect "https://www.scribd.com/document/809322199/Next-Topper-Dpp"
scribd2text bowmark ask 809322199 "Give me a short overview of the topic."
```

If your Bowmark setup specifically uses a bearer API key, set it locally in Termux. Do not paste it into source files or commit it:

```bash
echo 'export BOWMARK_API_KEY="YOUR_REPLACEMENT_KEY"' >> ~/.bashrc
source ~/.bashrc
test -n "$BOWMARK_API_KEY" && echo "Bowmark key loaded"
```

The key is optional for the documented Scribd MCP sign-in flow. Scribd2Text reads it from the environment and sends it only as an HTTPS bearer header when present. Never commit a real key, and rotate any key that has been exposed in chat or source control.

Bulk reconstruction is available for documents you own or have explicit permission to reproduce. Bowmark's `getDocumentText` supplies the source text. Scribd2Text turns that text into a clean, flowing document with paragraph spacing, heading detection, numbered and bulleted lists, and simple pipe-delimited tables. If the response includes explicit page text or form-feed page separators, those page boundaries are retained. Otherwise the text is reflowed naturally across the new document's pages rather than inventing original page breaks.

```bash
# Reconstruct a PDF (default)
scribd2text bowmark extract 123456789 --rights-confirmed

# Create an editable Word document
scribd2text bowmark extract 123456789 --rights-confirmed --format docx

# Export multiple documents as PDFs
scribd2text bowmark extract 123456789 987654321 --rights-confirmed --format pdf

# JSON/text are also available
scribd2text bowmark extract 123456789 --rights-confirmed --format json
scribd2text bowmark extract 123456789 --rights-confirmed --format txt
```

Files are written to `~/storage/downloads/Scribd2Text` on Termux when Android storage is available, otherwise to `output/`. Use `--output-dir PATH` to choose another folder and `--overwrite` to replace existing outputs. The reconstructed PDF/DOCX is a clean reflow, not a pixel-perfect copy: the source API must provide page geometry, fonts, images, and layout coordinates for those to be reproduced. The command requires the explicit `--rights-confirmed` acknowledgement and will not overwrite existing files by default.



## Convert a whole folder

To convert every supported file in a folder:

```bash
scribd2text batch ~/storage/downloads --format docx
```

Include subfolders with `--recursive`:

```bash
scribd2text batch ~/storage/downloads --format docx --recursive
```

If a large batch gets interrupted, run the same command again with `--resume`:

```bash
scribd2text batch ~/storage/downloads --format docx --recursive --resume
```

Scribd2Text keeps a small progress file in the output folder. It skips files that have already been converted and have not changed, retries failed files, and processes files that have changed. Keep the output folder and its `.scribd2text-batch.json` file together to keep the resume history.

## Use the browser interface

Start the local web interface:

```bash
scribd2text-web
```

Then open **http://127.0.0.1:8765** in a browser on the same device. You can upload a local PDF/image/approved JSON export, or enter a direct public HTTPS PDF URL. URL downloads use the same public-host and file validation as the CLI. The page is only available on your device, not to other people over the internet. Uploaded and downloaded source files are removed after conversion. On Termux, generated files are saved in `~/storage/downloads/Scribd2Text/output` so they are visible in Android's Downloads folder. On desktop systems, they are saved in `~/Scribd2Text/output`.

## Handy commands

| Command | What it does |
| --- | --- |
| `scribd2text doctor` | Checks your installation |
| `scribd2text inspect file.pdf` | Checks the text and OCR quality |
| `scribd2text extract file.pdf` | Extracts text to TXT |
| `scribd2text extract file.pdf --format docx` | Saves a Word document |
| `scribd2text batch ./docs --format txt --recursive` | Converts a folder and its subfolders |
| `scribd2text import-pages pages.json --format pdf` | Rebuilds a PDF from a complete authorised page-text export |

## Optional AI proofreading

AI proofreading is optional and switched off by default. If you enable it, the text from each page is sent to the AI provider you configure. Only use it for documents you are allowed to share with that provider.

Set these environment variables in Termux (do not put real keys in this repository):

```bash
export SCRIBD2TEXT_AI_BASE_URL="https://api.groq.com/openai/v1"
export SCRIBD2TEXT_AI_API_KEY="your-provider-key"
export SCRIBD2TEXT_AI_MODEL="your-provider-model"
```

Then explicitly turn it on for a command:

```bash
scribd2text extract document.pdf --format docx --ai-correct
```

Without `--ai-correct`, the document text is not sent to an AI provider.

## A note about Scribd links

A Scribd document page is not the same thing as a direct PDF download link. Scribd2Text cannot fetch content from a protected document page. If Scribd gives you permission to download or export the document, save that file to your device and open the saved file with Scribd2Text. If you cannot access or download it through an authorised option, this tool will not bypass that restriction.

## Running the tests

These commands are for development, not needed for normal use:

```bash
pip install -e ".[dev]"
pytest
```

## What's still being improved

- More accurate table and page-layout reconstruction.
- Clearer progress information for very large folders.
- More testing on real Android and Termux devices.
