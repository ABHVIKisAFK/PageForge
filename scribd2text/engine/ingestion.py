"""Read local PDFs/images and directly reachable public PDF URLs."""
from pathlib import Path
from urllib.parse import urlparse
import requests
import fitz
from PIL import Image
from .layout import clean_text
from .ocr import image_to_text
from ..models import Document, Page

MAX_DOWNLOAD_BYTES = 100 * 1024 * 1024
IMAGE_SUFFIXES = {".png", ".jpg", ".jpeg", ".tif", ".tiff", ".bmp", ".webp"}

class IngestionError(RuntimeError):
    pass

def download_public_pdf(url: str, destination: str | Path) -> Path:
    parsed = urlparse(url)
    if parsed.scheme != "https" or not parsed.netloc:
        raise IngestionError("Only valid HTTPS direct-file URLs are accepted.")
    target = Path(destination)
    target.parent.mkdir(parents=True, exist_ok=True)
    total = 0
    try:
        with requests.get(url, stream=True, timeout=(10, 30), allow_redirects=True) as r:
            r.raise_for_status()
            if urlparse(r.url).scheme != "https":
                raise IngestionError("Download redirected to a non-HTTPS address.")
            ctype = r.headers.get("Content-Type", "").lower()
            if "pdf" not in ctype and not urlparse(r.url).path.lower().endswith(".pdf"):
                raise IngestionError("URL did not return a direct PDF file.")
            with target.open("wb") as out:
                for chunk in r.iter_content(1024 * 128):
                    if not chunk: continue
                    total += len(chunk)
                    if total > MAX_DOWNLOAD_BYTES:
                        raise IngestionError("File exceeds the 100 MB download limit.")
                    out.write(chunk)
    except Exception:
        target.unlink(missing_ok=True)
        raise
    if target.read_bytes()[:5] != b"%PDF-":
        target.unlink(missing_ok=True)
        raise IngestionError("Downloaded file is not a valid PDF.")
    return target

def read_pdf(path: str | Path, ocr: bool = True, language: str = "eng", dpi: int = 180) -> Document:
    source = Path(path)
    if not source.is_file(): raise IngestionError(f"File not found: {source}")
    pages = []
    try:
        pdf = fitz.open(source)
        for i, page in enumerate(pdf, 1):
            text = clean_text(page.get_text("text", sort=True))
            origin = "pdf_text"
            confidence = None
            warnings = []
            if len(text.strip()) < 20 and ocr:
                try:
                    pix = page.get_pixmap(dpi=dpi, alpha=False)
                    image = Image.frombytes("RGB", [pix.width, pix.height], pix.samples)
                    text, confidence = image_to_text(image, language)
                    text = clean_text(text)
                    origin = "ocr"
                    if not text: warnings.append("No text detected on this page.")
                except Exception as exc:
                    warnings.append(f"OCR unavailable: {exc}")
            elif len(text.strip()) < 20:
                warnings.append("Very little embedded text; try OCR mode.")
            pages.append(Page(i, text, origin, confidence, warnings))
        metadata = dict(pdf.metadata or {})
        pdf.close()
    except Exception as exc:
        raise IngestionError(f"Could not read PDF: {exc}") from exc
    return Document(metadata.get("title") or source.stem, str(source), pages, metadata)

def read_image(path: str | Path, language: str = "eng") -> Document:
    source = Path(path)
    if source.suffix.lower() not in IMAGE_SUFFIXES: raise IngestionError("Unsupported image type.")
    if not source.is_file(): raise IngestionError(f"File not found: {source}")
    try:
        with Image.open(source) as im:
            text, confidence = image_to_text(im.convert("RGB"), language)
    except Exception as exc:
        raise IngestionError(f"Could not OCR image: {exc}") from exc
    return Document(source.stem, str(source), [Page(1, clean_text(text), "ocr", confidence)])
