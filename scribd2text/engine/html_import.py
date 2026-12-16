"""Import semantic text from a locally saved HTML document.

This deliberately parses the saved HTML document only. It does not fetch pages,
run JavaScript, inspect browser sessions, or request viewer-internal resources.
"""
from __future__ import annotations

from html.parser import HTMLParser
from pathlib import Path
import re

from ..models import Document, Page


class HTMLImportError(ValueError):
    """Raised when a saved HTML file has no usable document text."""


_BLOCK_TAGS = {
    "address", "article", "blockquote", "br", "dd", "div", "dl", "dt",
    "h1", "h2", "h3", "h4", "h5", "h6", "li", "main", "p", "pre",
    "section", "table", "tr",
}
_SKIP_TAGS = {
    "script", "style", "noscript", "template", "svg", "canvas", "iframe",
    "nav", "footer", "form", "button", "input", "select", "textarea",
}
_VOID_TAGS = {"area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"}
_HIDDEN_STYLE = re.compile(
    r"(?:display\s*:\s*none|visibility\s*:\s*hidden|opacity\s*:\s*0)",
    re.IGNORECASE,
)


class _VisibleTextParser(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.parts: list[str] = []
        self.stack: list[tuple[str, bool]] = []
        self.title_parts: list[str] = []
        self.in_title = False

    def _ignored(self) -> bool:
        return bool(self.stack and self.stack[-1][1])

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        parent_ignored = self._ignored()
        hidden = (
            parent_ignored
            or tag in _SKIP_TAGS
            or "hidden" in attrs
            or attrs.get("aria-hidden", "").lower() == "true"
            or bool(_HIDDEN_STYLE.search(attrs.get("style", "")))
        )
        if tag not in _VOID_TAGS:
            self.stack.append((tag, hidden))
        if tag == "title" and not hidden:
            self.in_title = True
        if tag in _BLOCK_TAGS and not hidden:
            self.parts.append("\n")

    def handle_startendtag(self, tag, attrs):
        self.handle_starttag(tag, attrs)
        self.handle_endtag(tag)

    def handle_endtag(self, tag):
        for index in range(len(self.stack) - 1, -1, -1):
            if self.stack[index][0] == tag:
                del self.stack[index:]
                break
        if tag == "title":
            self.in_title = False
        if tag in _BLOCK_TAGS and not self._ignored():
            self.parts.append("\n")

    def handle_data(self, data):
        if self.in_title and not self._ignored():
            self.title_parts.append(data)
        if not self._ignored() and not self.in_title:
            self.parts.append(data)


def read_saved_html(source: str | Path) -> Document:
    """Read visible semantic text from a user-saved HTML file, without network access."""
    path = Path(source).expanduser()
    if not path.is_file():
        raise HTMLImportError(f"HTML file not found: {path}")
    if path.stat().st_size > 25 * 1024 * 1024:
        raise HTMLImportError("HTML file is larger than the 25 MB import limit.")

    try:
        markup = path.read_text(encoding="utf-8", errors="replace")
        parser = _VisibleTextParser()
        parser.feed(markup)
        parser.close()
    except (OSError, ValueError) as exc:
        raise HTMLImportError(f"Could not parse the saved HTML file: {exc}") from exc

    text = "".join(parser.parts)
    text = re.sub(r"[\t\f\v ]+", " ", text)
    text = re.sub(r" *\n *", "\n", text)
    text = re.sub(r"\n{3,}", "\n\n", text).strip()
    title = " ".join(" ".join(parser.title_parts).split()) or path.stem
    if len(text) < 2:
        raise HTMLImportError(
            "No readable visible text was found in this HTML file. "
            "Save the page with its text visible, or use the screenshot OCR workflow."
        )

    return Document(
        title=title,
        source=str(path.resolve()),
        pages=[Page(1, text, "saved_html_visible_text")],
        metadata={
            "extraction": "local_saved_html_semantic_text",
            "page_boundaries_available": False,
            "original_geometry_available": False,
            "network_access": False,
            "note": (
                "Text was read from a locally saved HTML file. JavaScript-rendered "
                "content, original page geometry, images and typography are not included."
            ),
        },
    )
