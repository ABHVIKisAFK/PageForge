#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

CURRENT_STEP="starting"
on_error() {
    status=$?
    echo
    echo "Installation failed during: \${CURRENT_STEP} (exit code \${status})."
    echo "Fix the reported package/network error, then rerun: bash install_termux.sh"
    echo "If pkg cannot find a package, run: termux-change-repo"
    exit "\${status}"
}
trap on_error ERR

if [ -z "\${PREFIX:-}" ] || [ ! -d "\${PREFIX:-/nonexistent}/etc" ] || ! command -v pkg >/dev/null 2>&1; then
    echo "Error: this installer is for Termux on Android."
    echo 'For desktop systems, use: python -m pip install -e ".[ocr,web]"'
    exit 1
fi

if [ ! -f "pyproject.toml" ] || [ ! -d "scribd2text" ]; then
    echo "Error: run this script from the Scribd2Text project folder."
    exit 1
fi

echo "Scribd2Text local installer"
echo "Python: $(python --version 2>&1)"
echo "Architecture: $(uname -m)"
echo

CURRENT_STEP="updating Termux package lists"
echo "[1/4] \${CURRENT_STEP}..."
pkg update -y

CURRENT_STEP="installing native PDF, image and OCR tools"
echo "[2/4] \${CURRENT_STEP}..."
pkg install -y python python-pymupdf python-pillow tesseract

CURRENT_STEP="installing local Python dependencies"
echo "[3/4] \${CURRENT_STEP}..."
python -m pip install --upgrade pip
python -m pip install requests python-docx reportlab pytesseract Flask

CURRENT_STEP="installing Scribd2Text"
echo "[4/4] \${CURRENT_STEP}..."
# PyMuPDF and Pillow are supplied by Termux; preserve those native builds.
python -m pip install --no-deps -e .

echo
echo "Checking local features..."
python - <<'PY'
import fitz
import PIL
import pytesseract
import docx
import reportlab
import flask
print("  PyMuPDF: OK")
print("  Pillow: OK")
print("  Tesseract wrapper: OK")
print("  DOCX/PDF exporters: OK")
print("  Local web interface: OK")
PY

scribd2text doctor

echo
echo "Installation complete."
echo "Run: termux-setup-storage"
echo "Then: scribd2text-web"
echo "Or: scribd2text extract ~/storage/downloads/your-file.pdf"
