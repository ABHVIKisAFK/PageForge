"""Build a conservative, readable document from Bowmark full-text responses.

The source API may return plain text rather than page geometry. In that case we
preserve paragraphs and visible structural cues, but do not invent page breaks,
columns, images, or original typography.
"""
from __future__ import annotations

from typing import Any

from ..models import Document, Page
from .layout import clean_text


class ReconstructionError(ValueError):
    """Raised when a full-text response cannot be reconstructed."""


def document_from_bowmark_text(payload: Any, document_id: str) -> Document:
    """Convert Bowmark text/page data into the project's shared Document model."""
    if not isinstance(payload, dict):
        raise ReconstructionError("Bowmark returned an unsupported document-text response.")

    title = payload.get("title") or f"Scribd document {document_id}"
    if not isinstance(title, str):
        title = f"Scribd document {document_id}"

    raw_pages = payload.get("pages")
    pages: list[Page] = []
    if isinstance(raw_pages, list) and raw_pages:
        for index, item in enumerate(raw_pages, 1):
            if isinstance(item, str):
                number, text = index, item
            elif isinstance(item, dict):
                number = item.get("number", item.get("page", index))
                text = item.get("text", item.get("content"))
            else:
                raise ReconstructionError(f"Unsupported page entry at position {index}.")
            if not isinstance(number, int) or isinstance(number, bool) or number < 1:
                raise ReconstructionError(f"Invalid page number at position {index}.")
            if not isinstance(text, str):
                raise ReconstructionError(f"Page {number} has no text string.")
            pages.append(Page(number, clean_text(text), "bowmark_page_text"))
        pages.sort(key=lambda page: page.number)
        numbers = [page.number for page in pages]
        if numbers != list(range(1, len(pages) + 1)):
            raise ReconstructionError("Bowmark page data contains missing or duplicate page numbers.")
        layout_source = "page_text"
    else:
        text = payload.get("text")
        if not isinstance(text, str) or not text.strip():
            raise ReconstructionError("Bowmark returned no usable full text.")
        # Form-feed is an explicit page separator in text exports. Only use it
        # when it is actually present; never estimate page breaks from length.
        chunks = text.split("\f") if "\f" in text else [text]
        pages = [
            Page(index, clean_text(chunk), "bowmark_full_text")
            for index, chunk in enumerate(chunks, 1)
        ]
        pages = [page for page in pages if page.text]
        if not pages:
            raise ReconstructionError("Bowmark returned no usable full text.")
        layout_source = "explicit_page_separators" if "\f" in text else "flow_text"

    metadata = {
        "document_id": str(document_id),
        "reconstruction": "conservative_flow_layout",
        "layout_source": layout_source,
        "page_boundaries_available": layout_source in {"page_text", "explicit_page_separators"},\n        "original_geometry_available": False,
        "note": (
            "Page text supplied by source; original geometry is not available."
            if layout_source == "page_text"
            else "Reflowed from full text. Original page breaks, columns, images and typography were not supplied."
        ),
    }
    return Document(title, f"Bowmark Scribd document {document_id}", pages, metadata)
