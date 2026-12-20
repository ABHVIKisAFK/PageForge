"""Readable flow-layout PDF and DOCX exporters for reconstructed text."""
from __future__ import annotations

import re
from pathlib import Path
from xml.sax.saxutils import escape

from docx import Document as WordDocument
from docx.shared import Inches
from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.platypus import (
    SimpleDocTemplate, Paragraph, Spacer, PageBreak, ListFlowable,
    ListItem, Table, TableStyle, KeepTogether,
)

from ..models import Document


_HEADING_NUMBER = re.compile(r"^(?:chapter\s+\d+|\d+(?:\.\d+)*[.)]?\s+\S.{0,90})$", re.I)
_BULLET = re.compile(r"^\s*[-*•▪◦]\s+(.+)$")
_NUMBERED = re.compile(r"^\s*(\d+)[.)]\s+(.+)$")


def _blocks(text: str):
    """Yield conservative paragraph, heading, bullet and numbered-list blocks."""
    lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    paragraph: list[str] = []

    def flush():
        if paragraph:
            value = " ".join(part.strip() for part in paragraph if part.strip()).strip()
            paragraph.clear()
            if value:
                yield ("paragraph", value)

    index = 0
    while index < len(lines):
        line = lines[index].strip()
        if not line:
            yield from flush()
            index += 1
            continue
        if re.fullmatch(r"[-_=*]{3,}", line):
            yield from flush()
            yield ("rule", "")
            index += 1
            continue
        if line.startswith("|") and line.endswith("|"):
            yield from flush()
            table_rows = []
            while index < len(lines):
                candidate = lines[index].strip()
                if not (candidate.startswith("|") and candidate.endswith("|")):
                    break
                cells = [cell.strip() for cell in candidate.strip("|").split("|")]
                if not all(re.fullmatch(r":?-{3,}:?", cell or "") for cell in cells):
                    table_rows.append(cells)
                index += 1
            if table_rows:
                yield ("table", table_rows)
            continue
        bullet = _BULLET.match(line)
        numbered = _NUMBERED.match(line)
        if bullet:
            yield from flush()
            items = []
            while index < len(lines):
                match = _BULLET.match(lines[index].strip())
                if not match:
                    break
                items.append(match.group(1).strip())
                index += 1
            yield ("bullet_list", items)
            continue
        if numbered:
            yield from flush()
            items = []
            while index < len(lines):
                match = _NUMBERED.match(lines[index].strip())
                if not match:
                    break
                items.append(match.group(2).strip())
                index += 1
            yield ("numbered_list", items)
            continue
        is_heading = (
            len(line) <= 100
            and (
                line.startswith("# ")
                or _HEADING_NUMBER.match(line)
                or (line.isupper() and any(ch.isalpha() for ch in line) and len(line.split()) <= 8 and line.split()[-1].lower() not in {"at", "of", "to", "in", "for", "with", "by", "from"})
            )
        )
        if is_heading:
            yield from flush()
            yield ("heading", line.lstrip("# ").strip())
        else:
            paragraph.append(line)
        index += 1
    yield from flush()


def _is_equation(value: str) -> bool:
    return len(value) <= 180 and bool(re.search(r"(?:→|↔|⇌|=|\\rightarrow|\\leftrightarrow)", value)) and bool(
        re.search(r"[A-Z][a-z]?(?:[0-9]|\s*[+→=])", value)
    )


def _math_markup(value: str) -> str:
    """Escape OCR text, then typeset common chemical subscripts and math powers."""
    value = escape(value)
    value = re.sub(r"([A-Z][a-z]?)(\d+)", r"\1<sub>\2</sub>", value)
    value = re.sub(r"([A-Za-z])\^(\d+)", r"\1<super>\2</super>", value)
    value = value.replace(r"\rightarrow", "→").replace(r"\times", "×")
    return value


def export_reconstructed_pdf(doc: Document, path: str | Path) -> Path:
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    styles = getSampleStyleSheet()
    styles.add(ParagraphStyle(
        name="ReconstructedBody", parent=styles["BodyText"],
        fontName="Helvetica", fontSize=10.5, leading=16.5,
        textColor=colors.HexColor("#292D33"), spaceAfter=9, allowWidows=0, allowOrphans=0,
    ))
    styles.add(ParagraphStyle(
        name="ReconstructedHeading", parent=styles["Heading2"],
        fontName="Helvetica-Bold", fontSize=15, leading=19,
        textColor=colors.HexColor("#C85B27"), spaceBefore=16, spaceAfter=8, keepWithNext=True,
    ))
    styles.add(ParagraphStyle(
        name="ReconstructedTitle", parent=styles["Title"],
        alignment=TA_CENTER, fontSize=23, leading=28,
        textColor=colors.HexColor("#B84F20"), spaceAfter=24,
    ))
    styles.add(ParagraphStyle(
        name="ReconstructedEquation", parent=styles["ReconstructedBody"],
        fontName="Helvetica-Bold", fontSize=12, leading=19,
        alignment=TA_CENTER, backColor=colors.HexColor("#F4F5F7"),
        borderColor=colors.HexColor("#E5E7EB"), borderWidth=0.5,
        borderPadding=8, spaceBefore=5, spaceAfter=12,
    ))
    story = [Paragraph(escape(doc.title), styles["ReconstructedTitle"])]
    for page_index, page in enumerate(doc.pages):
        if page_index:
            story.append(PageBreak())
        if len(doc.pages) > 1:
            story.append(Paragraph(f"Page {page.number}", styles["Heading3"]))
        for kind, value in _blocks(page.text):
            if kind == "paragraph":
                if _is_equation(value):
                    story.append(Paragraph(_math_markup(value), styles["ReconstructedEquation"]))
                else:
                    story.append(Paragraph(_math_markup(value), styles["ReconstructedBody"]))
            elif kind == "heading":
                story.append(Paragraph(escape(value), styles["ReconstructedHeading"]))
            elif kind in {"bullet_list", "numbered_list"}:
                items = [
                    ListItem(Paragraph(_math_markup(item), styles["ReconstructedBody"]), leftIndent=10)
                    for item in value
                ]
                story.append(ListFlowable(
                    items, bulletType="bullet" if kind == "bullet_list" else "1",
                    leftIndent=18, bulletFontName="Helvetica", bulletFontSize=8,
                ))
                story.append(Spacer(1, 4))
            elif kind == "table":
                data = [[Paragraph(_math_markup(cell), styles["ReconstructedBody"]) for cell in row] for row in value]
                table = Table(data, repeatRows=1, hAlign="LEFT")
                table.setStyle(TableStyle([
                    ("GRID", (0, 0), (-1, -1), 0.4, colors.grey),
                    ("BACKGROUND", (0, 0), (-1, 0), colors.whitesmoke),
                    ("VALIGN", (0, 0), (-1, -1), "TOP"),
                    ("LEFTPADDING", (0, 0), (-1, -1), 5),
                    ("RIGHTPADDING", (0, 0), (-1, -1), 5),
                ]))
                story.extend([KeepTogether(table), Spacer(1, 8)])
            elif kind == "rule":
                story.append(Spacer(1, 5))
    def footer(canvas, _doc):
        canvas.saveState()
        canvas.setFont("Helvetica", 8)
        canvas.setFillColor(colors.grey)
        canvas.drawString(18 * mm, 12 * mm, "Reconstructed from extracted text")
        canvas.drawRightString(A4[0] - 18 * mm, 12 * mm, f"Page {canvas.getPageNumber()}")
        canvas.restoreState()
    SimpleDocTemplate(
        str(target), pagesize=A4, rightMargin=19 * mm, leftMargin=19 * mm,
        topMargin=20 * mm, bottomMargin=22 * mm,
        title=doc.title,
    ).build(story, onFirstPage=footer, onLaterPages=footer)
    return target


def export_reconstructed_docx(doc: Document, path: str | Path) -> Path:
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    out = WordDocument()
    section = out.sections[0]
    section.top_margin = Inches(0.7)
    section.bottom_margin = Inches(0.7)
    out.add_heading(doc.title, 0)
    for page_index, page in enumerate(doc.pages):
        if page_index:
            out.add_page_break()
        if len(doc.pages) > 1:
            out.add_heading(f"Page {page.number}", level=2)
        for kind, value in _blocks(page.text):
            if kind == "paragraph":
                out.add_paragraph(value)
            elif kind == "heading":
                out.add_heading(value, level=2)
            elif kind == "bullet_list":
                for item in value:
                    out.add_paragraph(item, style="List Bullet")
            elif kind == "numbered_list":
                for item in value:
                    out.add_paragraph(item, style="List Number")
            elif kind == "table":
                table = out.add_table(rows=0, cols=max(len(row) for row in value))
                table.style = "Light Shading Accent 1"
                for row in value:
                    cells = table.add_row().cells
                    for cell_index, cell in enumerate(row):
                        cells[cell_index].text = cell
            elif kind == "rule":
                out.add_paragraph("—" * 24)
    out.save(target)
    return target
