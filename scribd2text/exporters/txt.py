from pathlib import Path
from ..models import Document

def export_txt(doc: Document, path: str | Path) -> Path:
    target = Path(path); target.parent.mkdir(parents=True, exist_ok=True)
    with target.open("w", encoding="utf-8") as f:
        f.write(doc.title + "\n" + "=" * len(doc.title) + "\n\n")
        for page in doc.pages:
            f.write(f"\n[Page {page.number}]\n{page.text}\n")
    return target
