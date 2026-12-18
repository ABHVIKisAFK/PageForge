"""Built-in terminal search and conversion interface; no browser or companion app."""
from pathlib import Path
import os
import re

from .engine.ingestion import IMAGE_SUFFIXES, read_image, read_pdf
from .engine.pdf_pages import export_pdf_pages
from .exporters.docx import export_docx
from .exporters.json_export import export_json
from .exporters.original_pdf import export_original_pdf
from .exporters.pdf import export_pdf
from .exporters.txt import export_txt

SUPPORTED = IMAGE_SUFFIXES | {".pdf"}
EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}
SKIP_DIRS = {".git", ".venv", "venv", "__pycache__", "node_modules",
             ".tox", ".mypy_cache", ".pytest_cache", "site-packages"}
MAX_SCAN = 5000
MAX_RESULTS = 40


def search_roots():
    home = Path.home()
    candidates = [Path.cwd(), home / "storage" / "downloads",
                  home / "storage" / "shared", home / "Downloads"]
    roots, seen = [], set()
    for candidate in candidates:
        try:
            resolved = candidate.resolve()
            if resolved.is_dir() and resolved not in seen:
                roots.append(resolved)
                seen.add(resolved)
        except OSError:
            continue
    return roots


def _natural_key(path):
    return [(0, int(part)) if part.isdigit() else (1, part.casefold())
            for part in re.split(r"(\d+)", str(path))]


def find_files(query, roots=None):
    needle = query.casefold().strip()
    if not needle:
        return []
    matches, scanned, seen = [], 0, set()
    for root in roots if roots is not None else search_roots():
        for current, dirs, files in os.walk(root, followlinks=False):
            dirs[:] = [name for name in dirs if name not in SKIP_DIRS
                       and not (Path(current) / name).is_symlink()]
            for filename in files:
                scanned += 1
                if scanned > MAX_SCAN:
                    return sorted(matches[:MAX_RESULTS], key=_natural_key)
                path = Path(current) / filename
                if path.suffix.lower() not in SUPPORTED or path.is_symlink():
                    continue
                try:
                    resolved = path.resolve()
                    if resolved in seen or not resolved.is_file():
                        continue
                    seen.add(resolved)
                except OSError:
                    continue
                if needle in filename.casefold() or needle in str(path.parent).casefold():
                    matches.append(resolved)
                    if len(matches) >= MAX_RESULTS:
                        return matches
    def natural_key(path):
        return [int(part) if part.isdigit() else part.casefold()
                for part in re.split(r"(\d+)", str(path))]
    return sorted(matches, key=natural_key)


def _output_dir():
    downloads = Path.home() / "storage" / "downloads"
    folder = downloads / "PageForge" if downloads.is_dir() else Path.home() / "PageForge" / "output"
    folder.mkdir(parents=True, exist_ok=True)
    return folder


def _convert_pdf_pages(path, image_format):
    default_dpi = 180
    raw_dpi = input(f"Image resolution in DPI [{default_dpi}]: ").strip()
    dpi = int(raw_dpi) if raw_dpi else default_dpi
    quality = 90
    if image_format in {"jpg", "jpeg"}:
        raw_quality = input("JPEG quality (1–100) [90]: ").strip()
        quality = int(raw_quality) if raw_quality else 90
    output = _output_dir() / f"{path.stem}_pages"
    files = export_pdf_pages(path, output, image_format, dpi, quality)
    print(f"\nSaved {len(files)} page image(s) to: {output}")
    return files


def _convert(path):
    print("\nChoose output format:")
    if path.suffix.lower() in IMAGE_SUFFIXES:
        print("  1. searchable text PDF (OCR)")
        print("  2. image-preserving PDF (original appearance)")
        print("  3. Word document")
        print("  4. text file")
        print("  5. JSON")
        options = {"1": "pdf", "2": "image-pdf", "3": "docx", "4": "txt", "5": "json"}
    else:
        print("  1. searchable PDF")
        print("  2. Word document")
        print("  3. text file")
        print("  4. JSON")
        print("  5. split into PNG page images")
        print("  6. split into JPEG page images")
        print("  7. split into PNG pages and combine back into a visual PDF")
        options = {"1": "pdf", "2": "docx", "3": "txt", "4": "json",
                   "5": "page-png", "6": "page-jpg", "7": "page-pdf"}

    choice = input("Format [1]: ").strip() or "1"
    fmt = options.get(choice)
    if not fmt:
        print("That format choice is not valid.")
        return
    if fmt in {"page-png", "page-jpg", "page-pdf"}:
        image_format = "jpg" if fmt == "page-jpg" else "png"
        files = _convert_pdf_pages(path, image_format)
        if fmt == "page-pdf":
            output = _output_dir() / f"{path.stem}_visual.pdf"
            export_original_pdf(files, output)
            print(f"Combined visual PDF saved: {output}")
        return
    if fmt == "image-pdf":
        output = _output_dir() / f"{path.stem}.pdf"
        export_original_pdf([path], output)
    else:
        document = read_pdf(path) if path.suffix.lower() == ".pdf" else read_image(path)
        output = _output_dir() / f"{path.stem}.{fmt}"
        EXPORTERS[fmt](document, output)
    print(f"\nSaved: {output}")


def run_search():
    """Launch the built-in terminal search screen."""
    print("\n" + "=" * 48)
    print(" PAGEFORGE")
    print(" Search and convert files on this device")
    print("=" * 48)
    print("Searches local folders only. No browser or extra app is needed.")
    print("Type a filename or folder keyword. Type q to quit.")
    while True:
        try:
            query = input("\n⌕ Search files > ").strip()
        except (EOFError, KeyboardInterrupt):
            print("\nPageForge closed.")
            return 0
        if query.casefold() in {"q", "quit", "exit"}:
            print("PageForge closed.")
            return 0
        if not query:
            continue
        matches = find_files(query)
        if not matches:
            print("No matching PDF or image files found.")
            continue
        print(f"\nFound {len(matches)} file(s):")
        for index, path in enumerate(matches, 1):
            print(f"  {index:2}. {path}")
        try:
            selected = input("\nEnter a number to convert, comma-separated image numbers for one PDF, or Enter to search again: ").strip()
            if not selected:
                continue
            indexes = [int(value.strip()) for value in selected.split(",")]
            if any(index < 1 or index > len(matches) for index in indexes):
                print("Choose numbers from the list.")
                continue
            chosen = [matches[index - 1] for index in indexes]
            if len(chosen) > 1:
                if not all(path.suffix.lower() in IMAGE_SUFFIXES for path in chosen):
                    print("Multi-select is only available for image files.")
                    continue
                output = _output_dir() / "PageForge_images.pdf"
                export_original_pdf(chosen, output)
                print(f"\nSaved image-preserving PDF: {output}")
            else:
                _convert(chosen[0])
        except (ValueError, OSError, RuntimeError) as exc:
            print(f"Could not process that file: {exc}")
        except (EOFError, KeyboardInterrupt):
            print("\nReturning to search.")
