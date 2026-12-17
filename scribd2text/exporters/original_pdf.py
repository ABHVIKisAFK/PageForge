"""Export an ordered sequence of local images as a page-preserving PDF."""
from pathlib import Path
import re

from PIL import Image


def _natural_key(path: Path):
    """Sort page_2 before page_10 while keeping deterministic case-insensitive order."""
    return [
        int(part) if part.isdigit() else part.casefold()
        for part in re.split(r"(\d+)", path.name)
    ]


def export_original_pdf(image_paths, path: str | Path) -> Path:
    """Create a PDF containing each supplied image as one full-page image."""
    paths = sorted((Path(item) for item in image_paths), key=_natural_key)
    if not paths:
        raise ValueError("No page images are available for the image-preserving PDF.")
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    pages = []
    try:
        for source in paths:
            with Image.open(source) as image:
                pages.append(image.convert("RGB").copy())
        first, *remaining = pages
        first.save(
            target,
            "PDF",
            save_all=True,
            append_images=remaining,
            resolution=150.0,
        )
    finally:
        for page in pages:
            page.close()
    return target
