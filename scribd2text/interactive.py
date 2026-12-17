"""Built-in terminal search and conversion interface; no browser or companion app."""
from pathlib import Path
import sys

from .engine.ingestion import IMAGE_SUFFIXES, read_image, read_pdf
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


def find_files(query, roots=None):
    needle = query.casefold().strip()
    if not needle:
        return []
    matches, scanned, seen = [], 0, set()
    for root in roots if roots is not None else search_roots():
        for current, dirs, files in __import__("os").walk(root, followlinks=False):
            dirs[:] = [name for name in dirs if name not in SKIP_DIRS
                       and not (Path(current) / name).is_symlink()]
            for filename in files:
                scanned += 1
                if scanned > MAX_SCAN:
                    return matches[:MAX_RESULTS]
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
    return matches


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
        options = {"1": "pdf", "2": "docx", "3": "txt", "4": "json"}

    choice = input("Format [1]: ").strip() or "1"
    fmt = options.get(choice)
    if not fmt:
        print("That format choice is not valid.")
        return
    if fmt == "image-pdf":
        output = Path.home() / "storage" / "downloads" / "PageForge" / f"{path.stem}.pdf"
        output.parent.mkdir(parents=True, exist_ok=True)
        export_original_pdf([path], output)
    else:
        document = read_pdf(path) if path.suffix.lower() == ".pdf" else read_image(path)
        output = Path.home() / "storage" / "downloads" / "PageForge" / f"{path.stem}.{fmt}"
        output.parent.mkdir(parents=True, exist_ok=True)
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
            selected = input("\nEnter a number to convert, or press Enter to search again: ").strip()
            if not selected:
                continue
            index = int(selected)
            if not 1 <= index <= len(matches):
                print("Choose a number from the list.")
                continue
            _convert(matches[index - 1])
        except (ValueError, OSError, RuntimeError) as exc:
            print(f"Could not process that file: {exc}")
        except (EOFError, KeyboardInterrupt):
            print("\nReturning to search.")
