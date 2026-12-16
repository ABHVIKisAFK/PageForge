import pytest

flask = pytest.importorskip("flask")
from scribd2text import web

def test_home_page_is_available():
    response = web.app.test_client().get("/")
    assert response.status_code == 200
    assert b"Scribd2Text" in response.data

def test_download_route_rejects_untrusted_filename():
    response = web.app.test_client().get("/download/../../README.md")
    assert response.status_code == 404

def test_upload_rejects_unsupported_extension(tmp_path, monkeypatch):
    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    response = web.app.test_client().post(
        "/",
        data={"document": ( __import__("io").BytesIO(b"not a document"), "payload.exe"),
              "format": "txt"},
        content_type="multipart/form-data",
    )
    assert response.status_code == 400

def test_upload_rebuilds_approved_page_json_as_pdf(tmp_path, monkeypatch):
    import json
    import re
    from io import BytesIO

    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    payload = {
        "title": "Approved test document",
        "source": "approved-test-export",
        "expected_page_count": 2,
        "pages": [
            {"number": 1, "text": "First test page."},
            {"number": 2, "text": "Second test page."},
        ],
    }
    response = web.app.test_client().post(
        "/",
        data={
            "document": (BytesIO(json.dumps(payload).encode("utf-8")), "pages.json"),
            "format": "pdf",
        },
        content_type="multipart/form-data",
    )
    assert response.status_code == 200
    match = re.search(rb"/download/([0-9a-f]{32}\\.pdf)", response.data)
    assert match
    download = web.app.test_client().get("/download/" + match.group(1).decode())
    assert download.status_code == 200
    assert download.data.startswith(b"%PDF-")

