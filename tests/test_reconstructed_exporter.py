from scribd2text.models import Document, Page
from scribd2text.exporters.reconstructed import (
    _blocks,
    _normalise_reconstruction_text,
    export_reconstructed_docx,
    export_reconstructed_pdf,
)


SYLLABUS_OCR = """UNITS │ CHAPTERS │ MARKS UNIT - I<br>
Number Systems │ 1. Real Numbers │ 06 UNIT - II<br>
Algebra │ 2. Polynomials<br>3. Pair of Linear Equations in Two Variables<br>4. Quadratic Equations<br>5. Arithmetic Progressions │ 20 UNIT - III<br>
Coordinate Geometry │ 7. Coordinate Geometry │ 06 UNIT - IV<br>
Geometry │ 6. Triangles<br>10. Circles │ 15 UNIT - V<br>
Trigonometry │ 8. Introduction to Trigonometry<br>9. Some Applications of Trigonometry │ 12 UNIT - VI<br>
Mensuration │ 11. Areas Related to Circles<br>12. Surface Areas and Volumes │ 10 UNIT - VII<br>
Statistics & Probability │ 13. Statistics<br>14. Probability │ 11 INTERNAL ASSESSMENT<br>
Pen Paper Test & Multiple Assessments (10)<br>
+ Portfolio (05) + Lab Practical (05) │ (20) TOTAL │ 80 (+20) [Page 8] [Page 9]"""


def test_html_breaks_and_page_markers_are_cleaned():
    cleaned = _normalise_reconstruction_text("First<br>Second [Page 8] [Page 9]")
    assert cleaned == "First\nSecond"


def test_ocr_box_drawing_table_is_reconstructed_and_unit_labels_repaired():
    blocks = list(_blocks(SYLLABUS_OCR))
    tables = [value for kind, value in blocks if kind == "table"]
    assert len(tables) == 1
    table = tables[0]
    assert table[0] == ["UNITS", "CHAPTERS", "MARKS"]
    assert table[1][0] == "UNIT - I Number Systems"
    assert table[2][0] == "UNIT - II Algebra"
    assert table[-1][0] == "UNIT - VII Statistics & Probability"
    assert "Pair of Linear Equations in Two Variables" in table[2][1]
    assert not any("[Page" in str(cell) for row in table for cell in row)
    assert any("INTERNAL ASSESSMENT" in str(cell) for row in table for cell in row)


def test_reconstructed_pdf_and_docx_export_cleanly(tmp_path):
    doc = Document("CBSE Mathematics", "ocr", [Page(1, SYLLABUS_OCR, "ocr")])
    pdf = export_reconstructed_pdf(doc, tmp_path / "syllabus.pdf")
    docx = export_reconstructed_docx(doc, tmp_path / "syllabus.docx")
    assert pdf.is_file() and pdf.stat().st_size > 1000
    assert docx.is_file() and docx.stat().st_size > 1000
