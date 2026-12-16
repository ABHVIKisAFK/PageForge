#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

# Reliable Termux installer. Native Termux packages are installed before pip
# so Android does not try to compile Rust/C extensions on the phone.

CURRENT_STEP="starting"
on_error() {
    status=$?
    echo
    echo "Installation failed during: ${CURRENT_STEP} (exit code ${status})."
    echo "No project files were deleted. Fix the reported package/network error,"
    echo "then rerun: bash install_termux.sh"
    echo "If pkg cannot find a package, run: termux-change-repo"
    exit "${status}"
}
trap on_error ERR

if [ -z "${PREFIX:-}" ] || [ ! -d "${PREFIX:-/nonexistent}/etc" ] || ! command -v pkg >/dev/null 2>&1; then
    echo "Error: this installer is for Termux on Android."
    echo 'For desktop systems, use: python -m pip install -e ".[ocr,web,bowmark]"'
    exit 1
fi

if [ ! -f "pyproject.toml" ] || [ ! -d "scribd2text" ]; then
    echo "Error: run this script from the Scribd2Text project folder."
    exit 1
fi

echo "Scribd2Text Termux installer"
echo "Python: $(python --version 2>&1)"
echo "Architecture: $(uname -m)"
echo

CURRENT_STEP="updating Termux package lists"
echo "[1/5] ${CURRENT_STEP}..."
pkg update -y

CURRENT_STEP="installing Termux-native dependencies"
echo "[2/5] ${CURRENT_STEP}..."
pkg install -y python python-pymupdf python-pillow python-lxml python-rpds-py python-cryptography tesseract

CURRENT_STEP="checking native Python modules"
echo "[3/5] ${CURRENT_STEP}..."
python - <<'PY'
import importlib
modules = {
    "PyMuPDF": "fitz",
    "Pillow": "PIL",
    "lxml": "lxml",
    "rpds-py": "rpds",
    "cryptography": "cryptography",
}
failed = []
for label, module in modules.items():
    try:
        importlib.import_module(module)
        print(f"  OK  {label}")
    except Exception as exc:
        failed.append((label, str(exc)))
        print(f"  FAIL {label}: {exc}")
if failed:
    raise SystemExit("A Termux-native Python module is missing or broken.")
PY

CURRENT_STEP="installing Python dependencies"
echo "[4/5] ${CURRENT_STEP}..."
# pydantic-core is Rust-backed. Use the Termux-compatible wheel rather than
# allowing pip to attempt a source build for Android.
python -m pip install --only-binary=:all: "pydantic-core==2.50.5" --extra-index-url https://termux-user-repository.github.io/pypi/
python -m pip install requests python-docx reportlab pytesseract Flask "mcp>=1.26,<2"

CURRENT_STEP="installing Scribd2Text and validating dependencies"
echo "[5/5] ${CURRENT_STEP}..."
# Termux provides PyMuPDF and Pillow through pkg; do not replace them with pip.
python -m pip install --no-deps -e .
# Do not use `pip check` on Termux: native pkg-managed distributions can
# report incompatible metadata despite importing and working correctly.
# The import checks below plus `scribd2text doctor` validate runtime support.

echo
echo "Checking installed features..."
python - <<'PY'
from importlib.metadata import version
import fitz
import PIL
import lxml
import rpds
import cryptography
import pydantic_core
from mcp import ClientSession

for package in ("scribd2text", "mcp", "pydantic-core", "cryptography", "rpds-py", "PyMuPDF", "Pillow"):
    try:
        print(f"  {package}: {version(package)}")
    except Exception:
        print(f"  {package}: installed")
print("  MCP client import: OK")
print("  Native PDF/image/security modules: OK")
PY

scribd2text doctor

echo
echo "Installation complete."
echo "Try: scribd2text extract ~/storage/downloads/your-file.pdf"
