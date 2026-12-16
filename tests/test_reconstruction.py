import zipfile

import fitz
from docx import Document as WordDocument

from scribd2text.engine.reconstruction import (
    document_from_bowmark_text,
    ReconstructionError,
)
from scribd2text.exporters.reconstructed import (
    _blocks,
    export_reconstructed_docx,
    export_reconstructed_pdf,
)


def test_plain_full_text_becomes_flow_layout_without_fake_page_breaks():
    doc = document_from_bowmark_text({
        "title": "Study Notes",
        "text": "INTRODUCTION\\nThis is the first paragraph.\\nIt continues here.\\n\\n- First point\\n- Second point\\n\\nCONCLUSION\\nFinal paragraph.",
    }, "12345")
    assert len(doc.pages) == 1
    assert doc.metadata["layout_source"] == "flow_text"
    assert doc.metadata["original_geometry_available"] is False
    assert doc.pages[0].text.startswith("INTRODUCTION")


def test_explicit_page_data_is_preserved_in_order():
    doc = document_from_bowmark_text({
        "title": "Workbook",
        "pages": [
            {"number": 2, "text": "Second page"},
            {"number": 1, "text": "First page"},
        ],
    }, "12345")
    assert [page.number for page in doc.pages] == [1, 2]
    assert doc.metadata["layout_source"] == "page_text"


def test_form_feed_is_treated_as_explicit_page_boundary():
    doc = document_from_bowmark_text({"text": "Page one\\fPage two"}, "12345")
    assert [page.text for page in doc.pages] == ["Page one", "Page two"]


def test_rejects_empty_or_unexpected_text_response():
    for payload in ({}, {"text": ""}, None):
        try:
            document_from_bowmark_text(payload, "12345")
        except ReconstructionError:
            pass
        else:
            raise AssertionError("invalid payload should be rejected")


def test_block_parser_recognises_heading_paragraph_lists_and_pipe_table():
    blocks = list(_blocks(
        "INTRODUCTION\\nA normal paragraph.\\n\\n- One\\n- Two\\n\\n| A | B |\\n|---|---|\\n| 1 | 2 |"
    ))
    kinds = [kind for kind, _ in blocks]
    assert "heading" in kinds
    assert "paragraph" in kinds
    assert "bullet_list" in kinds
    assert "table" in kinds


def test_reconstructed_pdf_and_docx_are_valid(tmp_path):
    doc = document_from_bowmark_text({
        "title": "Reconstructed Notes",
        "text": "INTRODUCTION\\nA paragraph with readable content.\\n\\n1. First item\\n2. Second item\\n\\n| Name | Value |\\n|---|---|\\n| Alpha | 10 |",
    }, "12345")
    pdf_path = export_reconstructed_pdf(doc, tmp_path / "notes.pdf")
    docx_path = export_reconstructed_docx(doc, tmp_path / "notes.docx")

    with fitz.open(pdf_path) as pdf:
        extracted = "\\n".join(page.get_text() for page in pdf)
    assert "Reconstructed Notes" in extracted
    assert "readable content" in extracted
    assert "Alpha" in extracted

    assert zipfile.is_zipfile(docx_path)
    word = WordDocument(docx_path)
    assert any("Reconstructed Notes" in p.text for p in word.paragraphs)
    assert any("readable content" in p.text for p in word.paragraphs)
    assert len(word.tables) == 1
