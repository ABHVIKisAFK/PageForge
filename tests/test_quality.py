from scribd2text.models import Document, Page
from scribd2text.engine.quality import assess_document

def test_quality_reports_empty_and_low_confidence_pages():
    doc = Document("demo", "test", [
        Page(1, "Readable text", "ocr", 0.9),
        Page(2, "", "ocr", 0.2),
    ])
    report = assess_document(doc)
    assert report.page_count == 2
    assert report.pages_with_text == 1
    assert report.empty_pages == [2]
    assert report.low_confidence_pages == [2]
