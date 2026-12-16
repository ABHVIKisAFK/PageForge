#!/data/data/com.termux/files/usr/bin/bash
set -eu

# Install Scribd2Text on Android using Termux-native packages for libraries
# that are difficult or slow to build from source on mobile devices.

if [ -z "${PREFIX:-}" ] || [ ! -d "${PREFIX:-/nonexistent}/etc" ] || ! command -v pkg >/dev/null 2>&1; then
    echo "Error: this installer is for Termux on Android."
    echo "For desktop systems, use: python -m pip install -e \".[ocr,web]\""
    exit 1
fi

if [ ! -f "pyproject.toml" ] || [ ! -d "scribd2text" ]; then
    echo "Error: run this script from the Scribd2Text project folder."
    exit 1
fi

echo "[1/4] Updating Termux package lists..."
pkg update -y

echo "[2/4] Installing native packages..."
pkg install -y python python-pymupdf python-pillow python-lxml python-rpds-py python-cryptography tesseract

echo "[3/4] Installing Python dependencies..."
python -m pip install --only-binary=:all: "pydantic-core==2.50.5" --extra-index-url https://termux-user-repository.github.io/pypi/
python -m pip install requests python-docx reportlab pytesseract Flask "mcp>=1.26,<2"

echo "[4/4] Installing Scribd2Text..."
# Termux provides PyMuPDF and Pillow through pkg. --no-deps prevents pip
# from trying to replace those Android-native packages with source builds.
python -m pip install --no-deps -e .

echo
echo "Running installation checks..."
scribd2text doctor

echo
echo "Installation complete."
echo "Try: scribd2text extract ~/storage/downloads/your-file.pdf"
