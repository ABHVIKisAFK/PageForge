from pathlib import Path
from docx import Document as WordDocument
from ..models import Document

def export_docx(doc: Document, path: str | Path) -> Path:
    target = Path(path); target.parent.mkdir(parents=True, exist_ok=True)
    out = WordDocument()
    out.add_heading(doc.title, 0)
    for page in doc.pages:
        out.add_heading(f"Page {page.number}", level=2)
        for paragraph in page.text.split("\n"):
            if paragraph.strip(): out.add_paragraph(paragraph.strip())
    out.save(target)
    return target
