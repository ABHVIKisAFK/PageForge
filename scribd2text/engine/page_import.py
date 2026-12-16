"""Import page text from an authorised document-viewer export."""
import json
from pathlib import Path

from ..models import Document, Page
from .layout import clean_text


class PageImportError(ValueError):
    """Raised when a page-export file is invalid or incomplete."""


def read_page_export(path: str | Path) -> Document:
    """Read a JSON export containing ordered page text from an approved source.

    Expected shape:
    {
      "title": "Document title",
      "source": "approved-test-export",
      "expected_page_count": 2,
      "pages": [
        {"number": 1, "text": "Text on page one"},
        {"number": 2, "text": "Text on page two"}
      ]
    }
    """
    source = Path(path)
    if not source.is_file():
        raise PageImportError(f"Page export not found: {source}")
    try:
        payload = json.loads(source.read_text(encoding="utf-8"))
    except (OSError, UnicodeError, json.JSONDecodeError) as exc:
        raise PageImportError(f"Could not read page export JSON: {exc}") from exc

    if not isinstance(payload, dict):
        raise PageImportError("Page export must be a JSON object.")
    raw_pages = payload.get("pages")
    if not isinstance(raw_pages, list) or not raw_pages:
        raise PageImportError("Page export must contain a non-empty 'pages' array.")

    pages = []
    seen = set()
    for index, item in enumerate(raw_pages, 1):
        if not isinstance(item, dict):
            raise PageImportError(f"Page entry {index} must be an object.")
        number = item.get("number", index)
        text = item.get("text")
        if not isinstance(number, int) or isinstance(number, bool) or number < 1:
            raise PageImportError(f"Page entry {index} has an invalid page number.")
        if number in seen:
            raise PageImportError(f"Duplicate page number: {number}.")
        if not isinstance(text, str):
            raise PageImportError(f"Page {number} is missing its text string.")
        seen.add(number)
        pages.append(Page(number, clean_text(text), "authorised_page_export"))

    pages.sort(key=lambda page: page.number)
    numbers = [page.number for page in pages]
    expected_numbers = list(range(1, len(pages) + 1))
    if numbers != expected_numbers:
        raise PageImportError(
            f"Page sequence is incomplete: found {numbers[0]}–{numbers[-1]} "
            f"but expected consecutive pages starting at 1."
        )

    expected_count = payload.get("expected_page_count")
    if expected_count is not None:
        if not isinstance(expected_count, int) or isinstance(expected_count, bool) or expected_count < 1:
            raise PageImportError("'expected_page_count' must be a positive integer.")
        if expected_count != len(pages):
            raise PageImportError(
                f"Incomplete export: expected {expected_count} pages, received {len(pages)}."
            )

    title = payload.get("title") or source.stem
    origin = payload.get("source") or "authorised-page-export"
    if not isinstance(title, str) or not isinstance(origin, str):
        raise PageImportError("'title' and 'source' must be strings when provided.")
    return Document(title, origin, pages, {"imported_from": str(source)})
