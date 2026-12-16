"""Environment diagnostics for desktop and Termux installs."""
import importlib.util
import shutil
from importlib import metadata


def diagnose() -> dict:
    checks = []

    def add(name, status, detail, required=False):
        checks.append({"name": name, "status": status, "detail": detail, "required": required})

    required_packages = {
        "PyMuPDF": "fitz",
        "Pillow": "PIL",
        "python-docx": "docx",
        "ReportLab": "reportlab",
        "Requests": "requests",
    }
    for label, module in required_packages.items():
        if importlib.util.find_spec(module) is None:
            add(label, "missing", "Install the project dependencies again.", True)
        else:
            try:
                version = metadata.version(label.lower().replace(" ", "-"))
            except metadata.PackageNotFoundError:
                version = "installed"
            add(label, "ok", version, True)

    if importlib.util.find_spec("pytesseract") is None:
        add("Python OCR wrapper", "optional-missing",
            "Install with: pip install 'scribd2text[ocr]'")
    else:
        add("Python OCR wrapper", "ok", "pytesseract is installed")

    executable = shutil.which("tesseract")
    if not executable:
        add("Tesseract executable", "optional-missing",
            "Scanned-page OCR is unavailable. On Termux run: pkg install tesseract")
    else:
        try:
            import pytesseract
            version = str(pytesseract.get_tesseract_version())
            languages = sorted(pytesseract.get_languages(config=""))
            add("Tesseract executable", "ok", version)
            add("OCR languages", "ok" if languages else "warning",
                ", ".join(languages) if languages else "No language data found")
        except Exception as exc:
            add("Tesseract executable", "warning",
                f"Found at {executable}, but could not query it: {exc}")

    rish = shutil.which("rish")
    add(
        "Shizuku rish",
        "ok" if rish else "optional-missing",
        "Available for Android browser capture" if rish else
        "For phone capture, install Shizuku's rish helper in $PREFIX/bin/rish",
    )
    opener = shutil.which("termux-open-url")
    add(
        "Android URL opener",
        "ok" if opener else "optional-missing",
        "Available" if opener else "Install Termux tools: pkg install termux-tools",
    )

    try:
        import flask  # noqa: F401
        add("Local web interface", "ok", "Flask is installed")
    except ImportError:
        add("Local web interface", "optional-missing",
            "Install with: pip install 'scribd2text[web]'")

    return {
        "checks": checks,
        "required_missing": sum(c["required"] and c["status"] != "ok" for c in checks),
        "warnings": sum(c["status"] not in ("ok",) for c in checks),
    }
