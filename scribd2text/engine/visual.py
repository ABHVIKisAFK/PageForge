"""Sequential OCR for a local folder of authorised page images.

This module deliberately works on files supplied by the user. It does not open
websites, control a browser, or collect pages from online document viewers.
"""
from __future__ import annotations

import hashlib
import re
from pathlib import Path

from PIL import Image

from ..models import Document, Page
from .ingestion import IMAGE_SUFFIXES, read_image


class VisualSequenceError(ValueError):
    """Raised when a local page-image sequence is invalid."""


def _natural_key(path: Path):
    return [int(part) if part.isdigit() else part.casefold()
            for part in re.split(r"(\d+)", path.name)]


def read_image_sequence(directory: str | Path, language: str = "eng") -> Document:
    """OCR every supported image in filename order, rejecting duplicate pages."""
    root = Path(directory)
    if not root.is_dir():
        raise VisualSequenceError(f"Page-image folder does not exist: {root}")
    files = sorted(
        (p for p in root.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_SUFFIXES),
        key=_natural_key,
    )
    if not files:
        raise VisualSequenceError(
            "No page images found. Add PNG, JPG, TIFF, BMP or WebP files to the folder."
        )

    # Validate the entire sequence before OCR starts. This catches duplicates
    # even when optional OCR dependencies are not installed.
    seen_hashes = {}
    for path in files:
        digest_builder = hashlib.sha256()
        with path.open("rb") as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest_builder.update(chunk)
        digest = digest_builder.hexdigest()
        if digest in seen_hashes:
            previous = seen_hashes[digest]
            raise VisualSequenceError(
                f"Duplicate page image: {path.name} matches {previous}; remove the duplicate."
            )
        seen_hashes[digest] = path.name

    pages = []
    for number, path in enumerate(files, 1):
        try:
            page_doc = read_image(path, language=language)
        except Exception as exc:
            raise VisualSequenceError(f"Could not process page image {path.name}: {exc}") from exc
        page = page_doc.pages[0]
        pages.append(Page(number, page.text, "visual_ocr", page.confidence, page.warnings))

    return Document(root.name, str(root.resolve()), pages, {
        "extraction": "local_image_sequence",
        "image_files": [path.name for path in files],
        "page_count": len(pages),
    })
