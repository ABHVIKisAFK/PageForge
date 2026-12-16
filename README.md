# Scribd2Text

Turn PDFs and scanned pages into text files you can actually use.

Scribd2Text is a small tool that reads PDFs and images, recognises text in scanned pages, and saves the result in the format you need. You can use it from the Termux command line or open its simple local web page in your browser.

It works with files on your device and direct links to public PDF files. It does **not** unlock paid Scribd documents or get around logins, download limits, DRM, or other access restrictions. If you have permission to download a document, download it through the service's normal download/export option first, then give that file to Scribd2Text.

## What it can do

- Pull selectable text out of regular PDFs.
- Read scanned PDFs and pictures using OCR.
- Save results as TXT, DOCX, PDF, or JSON.
- Convert a whole folder of documents in one go.
- Pick up a batch job later without repeating files that have already finished.
- Check whether the required tools are installed.
- Offer an optional browser-based interface that stays on your device.
- Optionally proofread extracted text with an AI provider. This is off unless you turn it on.

## Install on Android with Termux

You only need to do this setup once.

**1. Install the required packages**

Open Termux and run:

```bash
pkg update && pkg upgrade
pkg install python git tesseract unzip
```

**2. Download the project**

Choose the method that matches the repository's visibility.

### If the GitHub repository is public

You can clone it directly from Termux:

```bash
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
```

### If the GitHub repository is private

A private repository cannot be cloned anonymously. You must be signed in to a GitHub account that has permission to access it.

1. Open the repository page in your browser and sign in to GitHub.
2. Open the private Scribd2Text repository.
3. Tap **Code**, then choose **Download ZIP**.
4. Wait for the ZIP file to finish downloading.
5. In Termux, allow storage access and extract it:

```bash
termux-setup-storage
cd ~/storage/downloads
unzip Scribd2text-main.zip
cd Scribd2text-main
```

If the downloaded ZIP has a slightly different filename, use that filename in the `unzip` command. GitHub may also name the extracted folder after the repository's default branch.

**Important:** Do not enter your normal GitHub account password into a `git clone` prompt. For private repositories, Git command-line access needs a properly configured SSH key or a personal access token. Downloading the ZIP through the browser is the simpler option if you do not want to set that up.

**3. Install Scribd2Text**

Make sure you are inside the extracted or cloned `Scribd2text` project folder, then run:

```bash
python -m pip install --upgrade pip
pip install -e ".[ocr,web]"
```

That's it. Check that everything is ready:

```bash
scribd2text doctor
```

If the `scribd2text` command is not found immediately after installation, close and reopen your Termux session, then try again.

## Your first document

Put the PDF or image somewhere you can find it in Termux. For example, if it is in your phone's Downloads folder:

```bash
termux-setup-storage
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

Then open **http://127.0.0.1:8765** in a browser on the same device. The page is only available on your device, not to other people over the internet. Uploaded files are processed locally and removed after conversion. Generated files are kept in `~/Scribd2Text/output`.

## Handy commands

| Command | What it does |
| --- | --- |
| `scribd2text doctor` | Checks your installation |
| `scribd2text inspect file.pdf` | Checks the text and OCR quality |
| `scribd2text extract file.pdf` | Extracts text to TXT |
| `scribd2text extract file.pdf --format docx` | Saves a Word document |
| `scribd2text batch ./docs --format txt --recursive` | Converts a folder and its subfolders |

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
