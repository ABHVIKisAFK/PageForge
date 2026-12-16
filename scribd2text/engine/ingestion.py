"""Read local PDFs/images and directly reachable public PDF URLs."""
from pathlib import Path
from urllib.parse import urlparse
import ipaddress
import socket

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


def _validate_public_pdf_url(url: str):
    """Reject URL forms and DNS answers that could target local/private networks."""
    try:
        parsed = urlparse(url)
        if (
            parsed.scheme.lower() != "https"
            or not parsed.hostname
            or parsed.username is not None
            or parsed.password is not None
            or parsed.port not in (None, 443)
        ):
            raise IngestionError("Only public HTTPS PDF URLs on the standard port are accepted.")

        host = parsed.hostname.encode("idna").decode("ascii").lower()
        if (host == "scribd.com" or host.endswith(".scribd.com")) and not parsed.path.lower().endswith(".pdf"):
            raise IngestionError(
                "Scribd page URLs are not direct PDF files. Use an authorised export or a local file you can access."
            )
        try:
            literal_ip = ipaddress.ip_address(host)
            addresses = [literal_ip]
        except ValueError:
            answers = socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM)
            addresses = [ipaddress.ip_address(item[4][0]) for item in answers]

        if not addresses or any(not address.is_global for address in addresses):
            raise IngestionError("URL host resolves to a non-public network address.")
        return parsed
    except IngestionError:
        raise
    except (OSError, UnicodeError, ValueError) as exc:
        raise IngestionError(f"Could not validate public PDF URL: {exc}") from exc


def download_public_pdf(url: str, destination: str | Path) -> Path:
    parsed = _validate_public_pdf_url(url)
    target = Path(destination)
    target.parent.mkdir(parents=True, exist_ok=True)
    total = 0
    try:
        # Redirects are deliberately disabled: every destination must be supplied
        # and validated explicitly rather than followed into a private network.
        with requests.get(url, stream=True, timeout=(10, 30), allow_redirects=False) as r:
            if 300 <= r.status_code < 400:
                raise IngestionError("PDF URL returned a redirect. Use its final public HTTPS PDF URL.")
            r.raise_for_status()
            response_url = urlparse(r.url)
            if response_url.scheme != "https" or response_url.hostname != parsed.hostname:
                raise IngestionError("PDF response changed host or used a non-HTTPS URL.")
            ctype = r.headers.get("Content-Type", "").lower()
            if "pdf" not in ctype and not response_url.path.lower().endswith(".pdf"):
                raise IngestionError("URL did not return a direct PDF file.")
            with target.open("wb") as out:
                for chunk in r.iter_content(1024 * 128):
                    if not chunk:
                        continue
                    total += len(chunk)
                    if total > MAX_DOWNLOAD_BYTES:
                        raise IngestionError("File exceeds the 100 MB download limit.")
                    out.write(chunk)
        with target.open("rb") as downloaded:
            signature = downloaded.read(5)
        if signature != b"%PDF-":
            raise IngestionError("Downloaded file is not a valid PDF.")
    except Exception:
        target.unlink(missing_ok=True)
        raise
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
