from pathlib import Path
from xml.sax.saxutils import escape
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, PageBreak
from ..models import Document

def export_pdf(doc: Document, path: str | Path) -> Path:
    target = Path(path); target.parent.mkdir(parents=True, exist_ok=True)
    styles = getSampleStyleSheet()
    story = [Paragraph(escape(doc.title), styles["Title"]), Spacer(1, 16)]
    for idx, page in enumerate(doc.pages):
        if idx: story.append(PageBreak())
        story.append(Paragraph(f"Page {page.number}", styles["Heading2"]))
        for para in page.text.split("\n"):
            if para.strip(): story.append(Paragraph(escape(para.strip()), styles["BodyText"]))
    SimpleDocTemplate(str(target), pagesize=A4).build(story)
    return target
