from pathlib import Path
from scribd2text.models import Document, Page
from scribd2text.exporters.txt import export_txt
from scribd2text.exporters.json_export import export_json
from scribd2text.exporters.docx import export_docx
from scribd2text.exporters.pdf import export_pdf

def sample():
    return Document("Sample title", "unit-test", [
        Page(1, "First page text", "pdf_text"),
        Page(2, "Second page text", "ocr", 0.91),
    ])

def test_all_exporters_create_nonempty_files(tmp_path):
    doc = sample()
    exporters = [
        export_txt(doc, tmp_path / "sample.txt"),
        export_json(doc, tmp_path / "sample.json"),
        export_docx(doc, tmp_path / "sample.docx"),
        export_pdf(doc, tmp_path / "sample.pdf"),
    ]
    for output in exporters:
        assert output.is_file()
        assert output.stat().st_size > 0

def test_json_export_keeps_page_metadata(tmp_path):
    output = export_json(sample(), tmp_path / "sample.json")
    text = output.read_text(encoding="utf-8")
    assert '"page_count": 2' in text
    assert '"confidence": 0.91' in text
