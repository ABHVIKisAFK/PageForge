# Scribd2Text

**Turn PDFs, scans and supported Scribd text sources into clean, usable documents.**

Scribd2Text is a Python tool designed to run on Android with Termux or on a desktop. It can extract text from local PDFs and images, run OCR on scanned pages, convert documents into common formats, process folders in batches, and use an optional Bowmark Scribd MCP connection for document search and text retrieval when the connected service exposes the required tools.

This README explains what the project currently does, how to install it, and how to download the source ZIP when the GitHub repository is private.

---

## What Scribd2Text can do

### Local PDF and image processing

- Extract selectable text from ordinary PDF files.
- OCR scanned PDFs and image files using Tesseract.
- Process common image formats: PNG, JPG/JPEG, TIFF, BMP and WebP.
- Clean extracted text and keep it organised by page.
- Report pages with little or no text and pages where OCR may need checking.
- Read Hindi when the matching Tesseract language data is installed.

### Export and document reconstruction

Export processed content as:

- **TXT** for plain text.
- **DOCX** for an editable Word document.
- **PDF** for a shareable document.
- **JSON** for structured output.

The Bowmark text-reconstruction path can recognise basic headings, paragraphs, numbered lists, bullet lists and simple pipe-style tables. It preserves page boundaries when the source explicitly supplies page-by-page text or form-feed separators. If the source only returns continuous text, Scribd2Text reflows it into a new document. It cannot recreate the exact original page design, fonts, images or columns unless the source provides that layout information.

### Bowmark Scribd connection

The optional Bowmark integration connects to a remote MCP service. Depending on the tools currently exposed by the service, it can:

- List the MCP tools available from the server.
- Search Scribd document listings.
- Retrieve document metadata.
- Ask a question about a document.
- Request full document text and export it as a reconstructed PDF, DOCX, TXT or JSON, if the server exposes a compatible full-text tool.

The integration uses the live server's advertised MCP schemas. For documents marked view-restricted, the export command requests the original PDF through Bowmark's `downloadDocument` tool and accepts it only when Bowmark reports `source: "scribd"` (the signed-in Scribd account has download access). If Bowmark returns its text-only fallback instead, Scribd2Text refuses to export it as an original PDF. For documents not marked view-restricted, it uses `getDocumentText` and reconstructs the returned text. The project has local tests for these paths, but a successful test suite does not prove that a live account can download a particular document.

### Batch conversion and resume

- Convert all supported files in a folder.
- Include subfolders with `--recursive`.
- Use `--resume` to keep a progress manifest, skip files already converted without changes, and retry failed or changed files.

### Local browser interface

The optional web interface runs on your own device at `http://127.0.0.1:8765`. It accepts local PDFs, images and approved page-text JSON exports. It can also fetch a directly accessible public HTTPS PDF URL. It is not a public website and does not expose a server to the internet.

### Installation checks and optional AI proofreading

- `scribd2text doctor` checks whether required components are installed.
- Optional AI proofreading can be enabled for a conversion with `--ai-correct`. It is off by default. When enabled, extracted text is sent to the AI provider configured by you.

---

## Install on Android (Termux)

There are two ways to get the project onto your phone:

1. **Download ZIP from GitHub.** This works for a private repository as long as you are signed in to an account that has access. It is the easiest method if you do not want to set up Git authentication.
2. **Clone with Git.** This is convenient for updates, but a private repository needs SSH or a personal access token configured first.

### Step 1: Prepare Termux

Open Termux and run:

```bash
pkg update -y
pkg install -y unzip
```

The project installer installs Python, Tesseract and the required native libraries itself. Install `git` separately only if you plan to clone the repository instead of downloading its ZIP.

Give Termux permission to access your phone's shared storage:

```bash
termux-setup-storage
```

Android will show a permission prompt. Tap **Allow**, then wait until Termux returns to its command prompt before entering the next command. You only need to grant this permission once.

### Step 2A: Download the ZIP (works with a private repository)

This is the recommended method if the repository is private.

1. Open this repository in your phone's browser: [Scribd2Text on GitHub](https://github.com/ABHVIKisAFK/Scribd2text).
2. Sign in to GitHub using the account that has permission to view this private repository. **Being given the repository link alone does not grant access.**
3. Open the repository's **Code** menu and choose **Download ZIP**.
4. Wait for the download to finish. GitHub downloads the source ZIP to your phone's Downloads folder.
5. If the mobile page does not show the Code menu or Download ZIP option, open the browser menu and enable **Desktop site**, then try again. Make sure you are still signed in to the account with repository access.
6. Return to Termux and run:

```bash
cd ~/storage/downloads
ls -lh
```

Find the ZIP filename in the list. For the main branch, GitHub will normally name it `Scribd2text-main.zip`. If yours has a different name, use the exact name shown by `ls`.

Extract it:

```bash
unzip "Scribd2text-main.zip"
```

Enter the extracted project folder:

```bash
cd "Scribd2text-main"
```

Check that you are in the right place:

```bash
ls
```

You should see files such as `README.md`, `pyproject.toml` and `install_termux.sh`, plus the `scribd2text` folder.

**If the ZIP or folder has a different name:** replace the example name in the commands with the exact filename or folder name shown on your phone. If you downloaded the ZIP more than once, Android or your browser may add a number to its filename.

**If `cd ~/storage/downloads` says the folder does not exist:** run `termux-setup-storage`, allow access in Android, wait for Termux to return to its prompt, and try again.

**Important:** downloading a private repository ZIP through the browser does not require a GitHub password in Termux, a personal access token, or an SSH key. You just need to be signed in to GitHub in the browser with an account that already has repository access.

### Step 2B: Clone with Git (optional)

For a public repository:

```bash
cd ~
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
```

For a private repository, first configure GitHub SSH access or a personal access token. Do not use your normal GitHub account password at a Git prompt. If you do not already have Git authentication set up, use the ZIP method above.

### Step 3: Install Scribd2Text

Make sure your current directory is the project folder containing `pyproject.toml`. Then run:

```bash
bash install_termux.sh
```

The installer:

1. Checks that it is running inside Termux and inside the project folder.
2. Updates Termux package lists.
3. Installs Termux-native Python, PDF/image libraries, `rpds-py`, `cryptography` and Tesseract.
4. Imports each native module to catch missing/broken packages before pip runs.
5. Installs the Termux-compatible `pydantic-core` wheel from the Termux User Repository (TUR), then installs the Python dependencies and MCP client.
6. Installs Scribd2Text, verifies the MCP/native imports, and runs `scribd2text doctor`. It deliberately skips `pip check`, which can falsely flag Termux-native packages as unsupported even when their modules import correctly.

The installer now reports which stage failed and gives the exact command to rerun after fixing a package or network problem. It is safe to rerun; it does not delete your project or documents. It validates Termux-native modules by importing them rather than relying on `pip check`, whose package metadata checks can produce false incompatibility warnings on Termux.

It uses Termux packages for libraries such as PyMuPDF and Pillow so pip does not have to compile those large packages from source on your phone. It also installs the Android-compatible `pydantic-core` wheel from the Termux User Repository (TUR), plus native `python-rpds-py` and `python-cryptography` packages from Termux before installing MCP. This avoids pip trying to build these Rust-backed dependencies from source on-device.

If the installer reports that a Termux package cannot be found, run `termux-change-repo`, select a working mirror, then run the installer again.

If you previously saw a `pydantic-core` / `maturin` / `rustup` build error, download the latest project ZIP and run the updated installer. The updated installer installs a Termux-compatible `pydantic-core` wheel and Termux's native `rpds-py` package first; it does not ask pip to compile these Rust extensions from source.

If installation stops, read the stage named in the error. Fix the package or network issue, then rerun `bash install_termux.sh` from the project folder. If Termux cannot locate native packages, run `termux-change-repo`, select a working mirror, and rerun the installer.

If Termux says `scribd2text: command not found` immediately after installation, close and reopen the Termux session and try again.

---

## Updating when you downloaded the ZIP

A ZIP download is a snapshot. It is not connected to Git, so `git pull` will not update that folder.

To install a newer version:

1. Download the latest ZIP from the private repository while signed in to GitHub.
2. Extract the new ZIP into Downloads.
3. Enter the newly extracted folder.
4. Run `bash install_termux.sh` again.

Keep any documents and output files you want to save before replacing or deleting an older project folder. Your API key should remain in your Termux home shell configuration, not inside the project folder.

---

## First use: process a local PDF or image

Put a PDF or image in your Android Downloads folder. Example:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf
```

By default, this extracts text to TXT. The output is placed in an `output` folder under the directory where you ran the command.

Choose another format:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf --format docx
scribd2text extract ~/storage/downloads/myfile.pdf --format pdf
scribd2text extract ~/storage/downloads/myfile.pdf --format json
```

Choose an exact output filename:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf --format docx --output result.docx
```

For a scanned PDF or image, OCR is enabled by default. Tesseract must be installed. To OCR Hindi, install the Hindi Tesseract language data supported by your Termux setup and use:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf --lang hin
```

To inspect extraction quality without exporting a file:

```bash
scribd2text inspect ~/storage/downloads/myfile.pdf
```

---

## Use Bowmark with a Scribd link

The Bowmark MCP server configured in this project is:

```text
https://api.bowmark.ai/mcp/site/scribd
```

The client connects over HTTPS. The API key is read from the `BOWMARK_API_KEY` environment variable if you have been issued one. The program does not need the key to be stored in the repository.

### 1. Configure your key (only if Bowmark gave you one)

In Termux, open your shell configuration:

```bash
nano ~/.bashrc
```

Add this line, replacing the placeholder with your own key:

```bash
export BOWMARK_API_KEY="YOUR_API_KEY"
```

Save in nano with **CTRL+O**, press **Enter**, then exit with **CTRL+X**.

Load the setting:

```bash
source ~/.bashrc
```

Check that it loaded without displaying the secret:

```bash
python -c 'import os; print("Bowmark key:", "configured" if os.getenv("BOWMARK_API_KEY") else "missing")'
```

Keep the quotation marks around the value. Never paste your real key into a README, Python file, Git commit, screenshot or public chat. If a key has been exposed, revoke it and use a replacement.

### 2. Check which tools Bowmark currently provides

```bash
scribd2text bowmark tools
```

This lists the tools and descriptions advertised by the live server. The exact set can change on the service side.

### 3. Search, inspect or ask about a document

Search:

```bash
scribd2text bowmark search "biology practice questions"
```

Inspect metadata using a Scribd link:

```bash
scribd2text bowmark inspect "https://www.scribd.com/document/809322199/Next-Topper-Dpp"
```

Ask a question:

```bash
scribd2text bowmark ask "https://www.scribd.com/document/809322199/Next-Topper-Dpp" "Give me a short overview of the topic."
```

You can use either a full Scribd document URL or a numeric document ID in these commands.

### 4. Export document text to a new file

For documents you own or are authorised to reproduce, the bulk export command accepts one or more Scribd URLs or IDs. It checks the document metadata first. For a document not marked view-restricted, it requests the full text and reconstructs it. For a view-restricted document, it requests the original PDF and proceeds only if Bowmark confirms the source is Scribd itself, meaning the connected Scribd account has download access.

PDF (default):

```bash
scribd2text bowmark extract "https://www.scribd.com/document/809322199/Next-Topper-Dpp" --rights-confirmed
```

Editable Word document:

```bash
scribd2text bowmark extract "https://www.scribd.com/document/809322199/Next-Topper-Dpp" --rights-confirmed --format docx
```

Export more than one document in one command:

```bash
scribd2text bowmark extract "https://www.scribd.com/document/809322199/Next-Topper-Dpp" "https://www.scribd.com/document/123456789/another-document" --rights-confirmed
```

Other supported output formats:

```bash
scribd2text bowmark extract "https://www.scribd.com/document/809322199/Next-Topper-Dpp" --rights-confirmed --format txt
scribd2text bowmark extract "https://www.scribd.com/document/809322199/Next-Topper-Dpp" --rights-confirmed --format json
```

On Termux, generated Bowmark exports are saved in:

```text
~/storage/downloads/Scribd2Text/
```

On other systems, the default is the project's `output/` folder. Choose another output folder with `--output-dir`. Existing files are not overwritten unless you add `--overwrite`.

**Important:** the restricted-document path requires a connected Scribd account that has permission to download the original PDF. Bowmark may return a text-only fallback when original download access is unavailable; Scribd2Text deliberately rejects that response instead of treating it as a PDF or using it to get around download restrictions. Public, non-view-restricted documents use Bowmark's `getDocumentText` tool. Run `scribd2text bowmark tools` to see the live tool signatures.

The output is a reconstructed document, not necessarily an exact copy of the Scribd page. When only text is returned, Scribd2Text can format the text but cannot recreate missing images, original fonts, exact page geometry or the original visual layout.

---

## Import page text from an approved export

Scribd2Text can also build a document from a JSON file containing page text supplied by an approved source.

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

The importer sorts the pages, checks for duplicate or missing page numbers, and checks `expected_page_count` if supplied. It refuses an incomplete page sequence. Use `--format docx`, `txt` or `json` for another output format, or `--output PATH` to choose the output filename.

This import command does not collect text from a Scribd viewer. The JSON must come from a source you are allowed to use.

---

## Convert a whole folder

Convert supported PDFs and images in a folder:

```bash
scribd2text batch ~/storage/downloads --format docx
```

Include subfolders:

```bash
scribd2text batch ~/storage/downloads --format docx --recursive
```

Resume a large batch after an interruption:

```bash
scribd2text batch ~/storage/downloads --format docx --recursive --resume
```

With `--resume`, Scribd2Text keeps a `.scribd2text-batch.json` progress file in the output folder. It skips files that have already been converted and have not changed, and retries failed or changed files. Keep the manifest with the output folder if you want to resume the same batch later.

---

## Use the browser interface

Start the local web interface:

```bash
scribd2text-web
```

Open this address in a browser on the same device:

```text
http://127.0.0.1:8765
```

You can upload a local PDF, image or approved page-text JSON export. You can also enter a direct public HTTPS PDF URL. The URL must point to a directly accessible PDF file; a normal Scribd document page is not a direct PDF URL.

The interface listens on the local device only. It is not intended to be exposed to the public internet. On Termux, generated files are saved under:

```text
~/storage/downloads/Scribd2Text/output/
```

---

## Desktop installation

On Linux, macOS or Windows, use a Python environment (a virtual environment is recommended). From the project folder, run:

```bash
python -m pip install -e ".[ocr,web,bowmark]"
scribd2text doctor
```

Then use the same `scribd2text` commands shown above. Install Tesseract separately if you need OCR, and make sure its executable is available on your PATH.

---

## Optional AI proofreading

AI proofreading is disabled unless you explicitly add `--ai-correct`. If enabled, page text is sent to the AI provider you configure. Only use this with documents you are permitted to share with that provider.

Set the provider details in your shell environment (do not commit real keys):

```bash
export SCRIBD2TEXT_AI_BASE_URL="https://api.groq.com/openai/v1"
export SCRIBD2TEXT_AI_API_KEY="YOUR_PROVIDER_KEY"
export SCRIBD2TEXT_AI_MODEL="YOUR_PROVIDER_MODEL"
```

Then opt in for a conversion:

```bash
scribd2text extract ~/storage/downloads/myfile.pdf --format docx --ai-correct
```

Without `--ai-correct`, the extracted document text is not sent to the configured AI provider.

---

## Command quick reference

| Command | Purpose |
| --- | --- |
| `scribd2text doctor` | Check installation |
| `scribd2text inspect FILE.pdf` | Check extraction and OCR quality |
| `scribd2text extract FILE.pdf` | Extract a local PDF to TXT |
| `scribd2text extract FILE.pdf --format docx` | Export as Word |
| `scribd2text bowmark tools` | List live Bowmark MCP tools |
| `scribd2text bowmark search "query"` | Search Scribd listings |
| `scribd2text bowmark inspect SCRIBD_URL` | Retrieve document metadata |
| `scribd2text bowmark ask SCRIBD_URL "question"` | Ask about a document |
| `scribd2text bowmark extract SCRIBD_URL --rights-confirmed` | Reconstruct a PDF from returned text |
| `scribd2text import-pages pages.json --format pdf` | Build a document from approved page-text JSON |
| `scribd2text batch FOLDER --recursive --resume` | Batch-convert and resume |

---

## Important notes and limitations

- A Scribd document page URL is not a direct PDF download URL. The ordinary `extract` command accepts local files or directly accessible public PDF URLs, not protected Scribd viewer pages.
- Bowmark search, metadata, Q&A and full-text export depend on the tools and access made available by the live Bowmark service.
- Full-text reconstruction needs a compatible Bowmark full-text tool. If it is missing, the export command cannot retrieve document text.
- Text-only reconstruction cannot restore original images, fonts, page dimensions or exact layout that the source does not provide.
- Use the tool only with documents you own or are authorised to process and reproduce. It does not bypass logins, DRM, paywalls, download restrictions or other access controls.
- Never store API keys in the repository. Keep them in environment variables and rotate any key that has been exposed.

## Run the tests (development)

From the project folder:

```bash
python -m pip install -e ".[dev]"
pytest
```


## Sequential visual OCR (local page images)

For page images that you are authorised to reproduce, place the images in one
folder and use zero-padded or numbered filenames such as `page_001.png`,
`page_002.png`, and `page_003.png`. Scribd2Text sorts filenames naturally,
OCRs each image, rejects byte-identical duplicates, and combines the pages in
order into one output document.

```bash
scribd2text visual extract ./my-page-images --format docx
```

You can also choose `txt`, `pdf`, or `json`, and specify an output path
with `-o`. This backend processes local image files only. It does not open
websites, control a browser, or collect pages from online document viewers.
