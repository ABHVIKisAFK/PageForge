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

## Start the local converter

```bash
scribd2text-web
```

Open `http://127.0.0.1:8765` for local file conversion only. Scribd capture is controlled by the separate native Android floating overlay described below. The local server also provides the loopback-only bridge used by that overlay.

The page supports:
- One local PDF, image or approved page-text JSON file.
- Multiple image files, treated as sequential pages.
- A direct HTTPS PDF file URL.

For multi-image uploads, the selection order is used to create a deterministic page sequence. If filenames contain page numbers, keep them in the intended order when selecting. Duplicate image files are rejected rather than silently repeated.

## Android full-screen capture with the floating overlay

This workflow uses a native Android floating pill rather than the browser dashboard. It captures only the currently visible document screen through ordinary Shizuku screen-capture commands. It does not inspect app-private storage, call hidden viewer endpoints, or bypass secure-screen protection. Use it only with material you are authorised to reproduce.

### One-time setup

1. Complete the [Shizuku setup guide](docs/SHIZUKU_SETUP.md), including the `rish -c id` connection test.
2. Install the Python project and Tesseract using `bash install_termux.sh`.
3. Start the local bridge in Termux and leave it running:

   ```bash
   python -m scribd2text.web
   ```

4. Download the **Scribd2Text Overlay debug APK** from the latest successful **Android overlay build** workflow run in the repository's Actions tab, install it, and grant **Display over other apps**.

### Use it

1. Open the document in the Scribd app and switch to full-screen mode.
2. Tap the floating **S2T** pill and choose **Calibrate next-page button**.
3. Tap the visible next-page button. The overlay records the screen coordinate and sends one normal UI tap through Shizuku.
4. Choose **Extract current document**. The tool captures the full screen, compares it with the previous page, saves a new page when the image changes, taps the calibrated next-page button, and repeats on a 1.5-second start-to-start cycle.
5. Use **Stop capture** whenever needed. OCR runs after the capture loop so OCR does not slow page turns.

Calibration is tied to the active screen resolution and orientation. A detected display change invalidates the current calibration and prompts you to calibrate again. Page-number labels are not used in full-screen mode. Three consecutive unchanged captures are used as the end/no-change signal. If the screenshot or tap command itself takes longer than 1.5 seconds, the cycle can overrun; this is reported in the capture metadata.

Outputs are saved under `~/storage/downloads/Scribd2Text/output`. The original-view PDF is assembled from the unique visible screenshots; the TXT file is OCR text from that PDF. A screenshot is a viewport image and is not guaranteed to correspond one-to-one with a source document page.

If Android returns a black or empty screenshot, the viewer may be applying secure-screen protection. Scribd2Text stops rather than attempting to bypass it.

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

Scribd2Text extracts text and preserves the captured visible screens in its original-view PDF. It does not promise a seamless reconstruction of the source document.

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

