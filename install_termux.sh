#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

CURRENT_STEP="starting"
on_error() {
    status=$?
    echo
    echo "PageForge installation failed during: ${CURRENT_STEP} (exit code ${status})."
    echo "Correct the reported error, then run: bash install_termux.sh"
    echo "If a package cannot be found, run: termux-change-repo"
    exit "${status}"
}
trap on_error ERR

if [ -z "${PREFIX:-}" ] || [ ! -d "${PREFIX:-/nonexistent}/etc" ] || ! command -v pkg >/dev/null 2>&1; then
    echo "This installer is for Termux on Android."
    echo 'For desktop installation, see README.md.'
    exit 1
fi

if [ ! -f "pyproject.toml" ] || [ ! -d "scribd2text" ]; then
    echo "Run this installer from the PageForge project directory."
    exit 1
fi

echo "PageForge for Termux"
echo
CURRENT_STEP="updating Termux packages"
pkg update -y

CURRENT_STEP="installing Python, Git, storage tools and OCR"
pkg install -y git python python-pymupdf python-pillow python-lxml tesseract termux-tools

CURRENT_STEP="installing PageForge dependencies"
python -m pip install requests python-docx reportlab pytesseract

CURRENT_STEP="installing PageForge"
python -m pip install --no-deps -e .

CURRENT_STEP="checking the installation"
python - <<'PY'
import fitz, PIL, pytesseract, docx, reportlab
print("Core PDF, image, Word and OCR libraries: OK")
PY

echo
pageforge doctor

echo
echo "PageForge is installed."
echo "If you have not already granted storage access, run: termux-setup-storage"
echo "Start the built-in terminal search screen with: pageforge"
echo "No browser or companion app is required for the terminal interface."
