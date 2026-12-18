"""Render each page of an authorised local PDF as an ordered image."""
from pathlib import Path
import tempfile

import fitz
from PIL import Image


class PDFPageRenderError(ValueError):
    """Raised when a PDF cannot be rendered into page images."""


def export_pdf_pages(
    source: str | Path,
    output_dir: str | Path,
    image_format: str = "png",
    dpi: int = 180,
    quality: int = 90,
) -> list[Path]:
    """Render a local PDF into one PNG or JPEG per page, preserving page order.

    Rendering is performed one page at a time to keep memory use bounded.
    Existing output files are never overwritten.
    """
    pdf_path = Path(source)
    destination = Path(output_dir)
    normalized = image_format.strip().lower().replace("jpg", "jpeg")
    if normalized not in {"png", "jpeg"}:
        raise PDFPageRenderError("Image format must be PNG or JPEG.")
    if not isinstance(dpi, int) or isinstance(dpi, bool) or not 72 <= dpi <= 600:
        raise PDFPageRenderError("DPI must be a whole number from 72 to 600.")
    if not isinstance(quality, int) or isinstance(quality, bool) or not 1 <= quality <= 100:
        raise PDFPageRenderError("JPEG quality must be a whole number from 1 to 100.")
    if not pdf_path.is_file():
        raise PDFPageRenderError(f"PDF not found: {pdf_path}")

    extension = "jpg" if normalized == "jpeg" else "png"
    rendered: list[Path] = []
    temporary: list[Path] = []
    try:
        destination.mkdir(parents=True, exist_ok=True)
        with fitz.open(pdf_path) as document:
            if document.is_encrypted:
                raise PDFPageRenderError("This PDF is password-protected and cannot be rendered without its password.")
            if document.page_count < 1:
                raise PDFPageRenderError("The PDF contains no pages.")
            targets = [
                destination / f"page_{number:04d}.{extension}"
                for number in range(1, document.page_count + 1)
            ]
            collisions = [path.name for path in targets if path.exists()]
            if collisions:
                raise PDFPageRenderError(
                    "Refusing to overwrite existing page image(s): " + ", ".join(collisions[:3])
                )

            scale = dpi / 72.0
            matrix = fitz.Matrix(scale, scale)
            for page, target in zip(document, targets):
                pixmap = page.get_pixmap(
                    matrix=matrix, colorspace=fitz.csRGB, alpha=False, annots=True
                )
                image = Image.frombytes("RGB", (pixmap.width, pixmap.height), pixmap.samples)
                with tempfile.NamedTemporaryFile(
                    prefix=f".{target.stem}-", suffix=f".{extension}",
                    dir=destination, delete=False
                ) as stream:
                    temp_path = Path(stream.name)
                temporary.append(temp_path)
                if normalized == "jpeg":
                    image.save(temp_path, format="JPEG", quality=quality, optimize=True)
                else:
                    image.save(temp_path, format="PNG", optimize=True)
                image.close()
                temp_path.replace(target)
                temporary.remove(temp_path)
                rendered.append(target)
        return rendered
    except PDFPageRenderError:
        for path in rendered:
            path.unlink(missing_ok=True)
        raise
    except Exception as exc:
        for path in rendered + temporary:
            path.unlink(missing_ok=True)
        raise PDFPageRenderError(f"Could not render PDF pages: {exc}") from exc
