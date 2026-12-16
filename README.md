# Scribd2Text

**Local-first OCR and document conversion for Android (Termux) and desktop.**

Scribd2Text converts documents you supply into editable Word files, PDFs, plain text or structured JSON. Processing runs locally. The project does not require an AI API key, cloud OCR service, or remote document-processing account.

## Features

- Extract selectable text from local PDFs.
- OCR scanned PDFs and image files with Tesseract.
- Combine multiple page images into one ordered document.
- Detect byte-identical duplicate page images before OCR.
- Import approved page-by-page text from JSON.
- Import visible semantic text from a locally saved HTML file, without network access or browser-session access.
- Export to DOCX, PDF, TXT or JSON.
- Inspect empty pages and low-confidence OCR results.
- Batch-convert folders and resume interrupted jobs.
- Use the optional local web interface from a phone or desktop browser.

The web interface binds to `127.0.0.1` only. Uploaded files are processed on-device and temporary source copies are removed after conversion. Generated files are stored in `~/storage/downloads/Scribd2Text/output` when Termux shared storage is available.

## Download the repository

There are two ways to get the source code. **Private downloads require access to this repository.** A public download only works if the repository owner has made the repository public.

### Public repository download

If the repository is public, you can download it without signing in:

- **ZIP download:** open [the repository](https://github.com/ABHVIKisAFK/Scribd2text), select **Code → Download ZIP**.
- **Termux / Git clone:**

```bash
git clone https://github.com/ABHVIKisAFK/Scribd2text.git
cd Scribd2text
```

Direct ZIP: [Download the main branch](https://github.com/ABHVIKisAFK/Scribd2text/archive/refs/heads/main.zip).

### Private repository download

If the repository is private, GitHub will only let you download it when the owner has invited your GitHub account and you have accepted the invitation.

- **ZIP download:** sign in to the GitHub account that has access, open the repository, then select **Code → Download ZIP**.
- **Termux / Git clone with GitHub CLI:**

```bash
pkg install -y gh
gh auth login
gh repo clone ABHVIKisAFK/Scribd2text
cd Scribd2text
```

- **Termux / Git clone with an already-configured SSH key:**

```bash
git clone git@github.com:ABHVIKisAFK/Scribd2text.git
cd Scribd2text
```

Do not put a GitHub password or personal access token directly into a clone URL or share it in chat. GitHub CLI or SSH authentication is safer.

## Android installation (Termux)

Install the current Termux app. If this repository is public, use the public clone command below. If it is private, first authenticate with an account that has repository access using the [private download instructions](#private-repository-download).

Then run:

```bash
pkg update -y
pkg install -y git termux-tools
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

Open `http://127.0.0.1:8765` in your browser. The page includes both the redesigned local-file converter and an **Android browser capture** panel for the Shizuku workflow. Use **Open Scribd**, sign in and verify the first page, return to the local page, then press **Start auto-capture**. The browser is brought forward and the capture runs in the background. Every run creates two outputs: an OCR-derived plain-text file and an original-view PDF made from the captured screen images. The capture waits for consecutive matching screen frames before accepting a view, with a three-second minimum settling interval after scrolling. Return to the local page to download both. The PDF preserves the visible layout and diagrams in each captured screen; overlapping viewport areas may still appear more than once, so it is a visual capture record rather than a seamless reconstruction of the source document.

The page supports:
- One local PDF, image or approved page-text JSON file.
- Multiple image files, treated as sequential pages.
- A direct HTTPS PDF file URL.

For multi-image uploads, the selection order is used to create a deterministic page sequence. If filenames contain page numbers, keep them in the intended order when selecting. Duplicate image files are rejected rather than silently repeated.

## Android browser capture with Shizuku

**New to Shizuku?** Follow the [step-by-step Shizuku and Termux setup guide](docs/SHIZUKU_SETUP.md). It includes the download links, Wireless debugging pairing, starting Shizuku, exporting the Termux helper files, and testing the connection. Shizuku is available through the [IzzyOnDroid F-Droid-compatible repository](https://apt.izzysoft.de/fdroid/index/apk/moe.shizuku.privileged.api). This is a third-party F-Droid-compatible repository, not the main F-Droid app listing. You can also use the [official Shizuku releases](https://github.com/RikkaApps/Shizuku/releases).

For a document you are authorised to reproduce, the Android capture command can open a Scribd URL, bring the browser back to the foreground, scroll the visible document, OCR each screen locally, remove repeated lines in overlapping scroll views, and export an OCR text file plus a visual PDF. The text file is generated by OCRing the finished PDF, while the PDF is retained unchanged.

One-time setup:

1. Complete the [Shizuku setup guide](docs/SHIZUKU_SETUP.md), including the `rish -c id` connection test.
2. Make sure Tesseract and the requested language pack are installed. The Termux installer installs Tesseract.

Run:

```bash
scribd2text phone capture "https://www.scribd.com/document/123456/example"
```

The command opens the link in your browser. Sign in normally if required, confirm you can view the first page, then return to Termux and press Enter. Scribd2Text brings the same URL back to the foreground and starts capturing. It scrolls the screen, OCRs visible text, detects repeated end-of-document screens, and saves an OCR text file and an original-view PDF. The PDF is assembled from the unique visible screen captures (so overlapping scroll areas may appear more than once):

```
~/storage/downloads/Scribd2Text/scribd-document.docx
~/storage/downloads/Scribd2Text/scribd-document.pdf
```

Options:

```bash
scribd2text phone capture "https://www.scribd.com/document/123456/example" --lang eng+hin
scribd2text phone capture "https://www.scribd.com/document/123456/example" --max-screens 400 --scroll-wait 2
scribd2text phone capture "https://www.scribd.com/document/123456/example" --output ~/storage/downloads/Scribd2Text/my-document.txt
```

Press Ctrl+C in Termux to stop early. The default cap is 250 screen captures. The page counter is detected when it is legible in the OCR text. A screen capture is a viewport segment, not necessarily one original PDF page; the exporter labels captured segments in sequence. The TXT file contains OCR text extracted from the finished PDF. The original-view PDF retains the captured screen appearance, including visible diagrams and layout, but is not guaranteed to be one PDF page per original viewer page.

If Android returns a black or empty screenshot, the viewer may be using secure-screen protection. Scribd2Text stops rather than attempting to bypass it. It uses only ordinary Android screen capture and scroll input; it does not inspect app-private storage or call hidden viewer endpoints.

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

### Import a locally saved HTML page

Save the page as an HTML file in your browser, then import its visible semantic text locally:

```bash
scribd2text import-html ~/storage/downloads/saved-page.html --format docx
```

This reads the saved file only. It does not run page JavaScript, access your browser session, fetch hidden viewer resources, or recreate original page geometry. If the saved file contains only a script-driven viewer shell, use the existing visible-screen OCR workflow instead.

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

