"""Basic extraction quality checks and machine-readable reports."""
from dataclasses import dataclass
from .layout import clean_text
from ..models import Document

@dataclass
class QualityReport:
    page_count: int
    pages_with_text: int
    empty_pages: list[int]
    low_confidence_pages: list[int]
    warnings: list[str]

    def to_dict(self):
        return {
            "page_count": self.page_count,
            "pages_with_text": self.pages_with_text,
            "empty_pages": self.empty_pages,
            "low_confidence_pages": self.low_confidence_pages,
            "warnings": self.warnings,
        }

def assess_document(doc: Document, confidence_threshold: float = 0.65) -> QualityReport:
    empty = [p.number for p in doc.pages if not clean_text(p.text)]
    low = [p.number for p in doc.pages if p.confidence is not None and p.confidence < confidence_threshold]
    warnings = []
    if empty: warnings.append(f"{len(empty)} page(s) contain no extracted text.")
    if low: warnings.append(f"{len(low)} OCR page(s) have confidence below {confidence_threshold:.0%}.")
    if not doc.pages: warnings.append("No pages were extracted.")
    return QualityReport(len(doc.pages), len(doc.pages) - len(empty), empty, low, warnings)
