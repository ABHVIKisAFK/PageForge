"""Stream local images into a page-preserving PDF without OCR."""
from io import BytesIO
from pathlib import Path
import re
import tempfile

import fitz
from PIL import Image, ImageOps


def _natural_key(path: Path):
    """Sort page_2 before page_10 with deterministic case-insensitive ordering."""
    return [int(part) if part.isdigit() else part.casefold()
            for part in re.split(r"(\d+)", path.name)]


def export_original_pdf(image_paths, path: str | Path) -> Path:
    """Create a PDF with one original image per page, processing images one at a time."""
    paths = sorted((Path(item) for item in image_paths), key=_natural_key)
    if not paths:
        raise ValueError("No page images are available for the image-preserving PDF.")

    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    temporary = None
    document = fitz.open()
    try:
        for source in paths:
            with Image.open(source) as opened:
                image = ImageOps.exif_transpose(opened).convert("RGB")
                buffer = BytesIO()
                image.save(buffer, format="PNG", optimize=True)
                width, height = image.size
                image.close()

            # Use 150 DPI-equivalent page dimensions while retaining each image's aspect ratio.
            scale = 72.0 / 150.0
            page = document.new_page(width=width * scale, height=height * scale)
            page.insert_image(page.rect, stream=buffer.getvalue())
            buffer.close()

        with tempfile.NamedTemporaryFile(
            prefix=f".{target.stem}-", suffix=".pdf", dir=target.parent, delete=False
        ) as stream:
            temporary = Path(stream.name)
        document.save(temporary, garbage=4, deflate=True)
        document.close()
        temporary.replace(target)
        return target
    except Exception:
        document.close()
        if temporary is not None:
            temporary.unlink(missing_ok=True)
        raise
