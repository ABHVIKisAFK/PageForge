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
