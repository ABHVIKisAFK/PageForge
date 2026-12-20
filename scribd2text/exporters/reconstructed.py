"""Readable flow-layout PDF and DOCX exporters for reconstructed text."""
from __future__ import annotations

import html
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
_PAGE_MARKER = re.compile(r"\s*\[\s*page\s+\d+\s*\]", re.I)
_UNIT_MARKER = re.compile(r"\b(UNIT\s*[-–—]?\s*[IVXLC]+)\b", re.I)
_BR_TAG = re.compile(r"<\s*br\s*/?\s*>", re.I)
_BLOCK_TAG = re.compile(r"</?\s*(?:p|div|li|tr|h[1-6])\b[^>]*>", re.I)
_ANY_TAG = re.compile(r"<[^>]+>")


def _normalise_reconstruction_text(text: str) -> str:
    """Turn OCR HTML fragments into readable lines without changing source data."""
    value = html.unescape(str(text or ""))
    value = _BR_TAG.sub("\n", value)
    value = _BLOCK_TAG.sub("\n", value)
    value = _ANY_TAG.sub("", value)
    value = value.replace("\xa0", " ").replace("\r\n", "\n").replace("\r", "\n")
    value = _PAGE_MARKER.sub("", value)
    lines = [re.sub(r"[ \t]+", " ", line).strip() for line in value.split("\n")]
    return re.sub(r"\n{3,}", "\n\n", "\n".join(lines)).strip()


def _split_table_row(line: str) -> list[str] | None:
    """Recognise OCR tables using either Markdown pipes or box-drawing separators."""
    if "│" in line:
        cells = [cell.strip() for cell in line.split("│")]
    elif line.count("|") >= 2:
        cells = [cell.strip() for cell in line.strip().strip("|").split("|")]
    else:
        return None
    if len(cells) < 3:
        return None
    return cells


def _repair_unit_labels(rows: list[list[str]]) -> list[list[str]]:
    """Move UNIT labels accidentally appended to the marks column into column one."""
    if not rows:
        return rows
    repaired = [list(row) for row in rows]
    pending = ""
    if repaired:
        header = repaired[0]
        if header:
            match = _UNIT_MARKER.search(header[-1])
            if match:
                pending = match.group(1).upper().replace("  ", " ")
                header[-1] = _UNIT_MARKER.sub("", header[-1]).strip()
    for row in repaired[1:]:
        if not row:
            continue
        if pending:
            row[0] = f"{pending} {row[0]}".strip()
            pending = ""
        match = _UNIT_MARKER.search(row[-1])
        if match:
            pending = match.group(1).upper().replace("  ", " ")
            row[-1] = _UNIT_MARKER.sub("", row[-1]).strip()
    return repaired


def _blocks(text: str):
    """Yield conservative paragraph, heading, list and table blocks."""
    lines = _normalise_reconstruction_text(text).split("\n")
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

        row = _split_table_row(line)
        if row:
            yield from flush()
            table_rows = []
            while index < len(lines):
                candidate_line = lines[index].strip()
                candidate = _split_table_row(candidate_line)
                if not candidate:
                    # OCR often puts each chapter on a separate line inside one table cell.
                    continuation = _NUMBERED.match(candidate_line)
                    if continuation and table_rows and len(table_rows[-1]) > 1:
                        table_rows[-1][1] = (table_rows[-1][1] + "\\n" + candidate_line).strip()
                        index += 1
                        continue
                    break
                if not all(re.fullmatch(r":?-{3,}:?", cell or "") for cell in candidate):
                    table_rows.append(candidate)
                index += 1
            table_rows = _repair_unit_labels(table_rows)
            if table_rows:
                width = max(len(item) for item in table_rows)
                yield ("table", [item + [""] * (width - len(item)) for item in table_rows])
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
                or (line.isupper() and any(ch.isalpha() for ch in line) and len(line.split()) <= 12)
            )
        )
        if is_heading:
            yield from flush()
            yield ("heading", line.lstrip("# ").strip())
        else:
            paragraph.append(line)
        index += 1
    yield from flush()


def _pdf_table(rows, styles):
    data = [[Paragraph(escape(cell), styles["ReconstructedTableCell"]) for cell in row] for row in rows]
    column_count = max(len(row) for row in rows)
    table = Table(data, colWidths=None, repeatRows=1, hAlign="LEFT", splitByRow=1)
    table.setStyle(TableStyle([
        ("GRID", (0, 0), (-1, -1), 0.45, colors.HexColor("#CBD5E1")),
        ("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#E8EEF7")),
        ("TEXTCOLOR", (0, 0), (-1, 0), colors.HexColor("#172554")),
        ("FONTNAME", (0, 0), (-1, 0), "Helvetica-Bold"),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("LEFTPADDING", (0, 0), (-1, -1), 6),
        ("RIGHTPADDING", (0, 0), (-1, -1), 6),
        ("TOPPADDING", (0, 0), (-1, -1), 5),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
    ]))
    return table


def export_reconstructed_pdf(doc: Document, path: str | Path) -> Path:
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    styles = getSampleStyleSheet()
    styles.add(ParagraphStyle(
        name="ReconstructedBody", parent=styles["BodyText"],
        fontName="Helvetica", fontSize=9.5, leading=14,
        spaceAfter=7, allowWidows=0, allowOrphans=0,
    ))
    styles.add(ParagraphStyle(
        name="ReconstructedHeading", parent=styles["Heading2"],
        fontName="Helvetica-Bold", fontSize=13, leading=17,
        spaceBefore=12, spaceAfter=6, keepWithNext=True,
        textColor=colors.HexColor("#172554"),
    ))
    styles.add(ParagraphStyle(
        name="ReconstructedTitle", parent=styles["Title"],
        alignment=TA_CENTER, fontSize=19, leading=24, spaceAfter=18,
        textColor=colors.HexColor("#172554"),
    ))
    styles.add(ParagraphStyle(
        name="ReconstructedTableCell", parent=styles["BodyText"],
        fontName="Helvetica", fontSize=8.3, leading=11,
        spaceAfter=0, allowWidows=0, allowOrphans=0,
    ))
    story = [Paragraph(escape(doc.title), styles["ReconstructedTitle"])]
    for page_index, page in enumerate(doc.pages):
        if page_index:
            story.append(PageBreak())
        if len(doc.pages) > 1:
            story.append(Paragraph(f"Page {page.number}", styles["Heading3"]))
        for kind, value in _blocks(page.text):
            if kind == "paragraph":
                story.append(Paragraph(escape(value), styles["ReconstructedBody"]))
            elif kind == "heading":
                story.append(Paragraph(escape(value), styles["ReconstructedHeading"]))
            elif kind in {"bullet_list", "numbered_list"}:
                items = [
                    ListItem(Paragraph(escape(item), styles["ReconstructedBody"]), leftIndent=10)
                    for item in value
                ]
                story.append(ListFlowable(
                    items, bulletType="bullet" if kind == "bullet_list" else "1",
                    leftIndent=18, bulletFontName="Helvetica", bulletFontSize=8,
                ))
                story.append(Spacer(1, 4))
            elif kind == "table":
                story.extend([_pdf_table(value, styles), Spacer(1, 8)])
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
        str(target), pagesize=A4, rightMargin=16 * mm, leftMargin=16 * mm,
        topMargin=17 * mm, bottomMargin=20 * mm,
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
                table.autofit = True
                for row in value:
                    cells = table.add_row().cells
                    for cell_index, cell in enumerate(row):
                        cells[cell_index].text = cell
            elif kind == "rule":
                out.add_paragraph("—" * 24)
    out.save(target)
    return target
