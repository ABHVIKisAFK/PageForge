import json
import pytest

from scribd2text.engine.page_import import read_page_export, PageImportError


def test_imports_and_orders_all_pages(tmp_path):
    source = tmp_path / "pages.json"
    source.write_text(json.dumps({
        "title": "Test document",
        "source": "approved-test-export",
        "expected_page_count": 2,
        "pages": [
            {"number": 2, "text": "Second page"},
            {"number": 1, "text": "First page"},
        ],
    }), encoding="utf-8")

    doc = read_page_export(source)
    assert doc.title == "Test document"
    assert [page.number for page in doc.pages] == [1, 2]
    assert doc.pages[0].text == "First page"


def test_rejects_missing_page(tmp_path):
    source = tmp_path / "pages.json"
    source.write_text(json.dumps({
        "expected_page_count": 3,
        "pages": [
            {"number": 1, "text": "First"},
            {"number": 3, "text": "Third"},
        ],
    }), encoding="utf-8")

    with pytest.raises(PageImportError, match="incomplete"):
        read_page_export(source)


def test_rejects_expected_count_mismatch(tmp_path):
    source = tmp_path / "pages.json"
    source.write_text(json.dumps({
        "expected_page_count": 3,
        "pages": [
            {"number": 1, "text": "First"},
            {"number": 2, "text": "Second"},
        ],
    }), encoding="utf-8")

    with pytest.raises(PageImportError, match="expected 3 pages"):
        read_page_export(source)
