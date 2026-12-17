import json
import re
from io import BytesIO

import pytest

pytest.importorskip("flask")
from scribd2text import web


def _png(colour):
    from PIL import Image
    buffer = BytesIO()
    Image.new("RGB", (48, 64), colour).save(buffer, format="PNG")
    buffer.seek(0)
    return buffer


def _paths(tmp_path, monkeypatch):
    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")


def _download_name(response):
    match = re.search(rb"/download/([0-9a-f]{32}\.(?:txt|docx|pdf|json))", response.data)
    assert match
    return match.group(1).decode()


def test_home_is_pageforge_local_file_only():
    response = web.app.test_client().get("/")
    assert response.status_code == 200
    assert b"PageForge" in response.data
    assert b"Direct PDF link" not in response.data


def test_download_rejects_untrusted_filename():
    assert web.app.test_client().get("/download/../../README.md").status_code == 404


def test_upload_requires_a_file(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    response = web.app.test_client().post("/", data={"format": "txt"})
    assert response.status_code == 400
    assert b"Choose at least one local file" in response.data


def test_upload_rejects_unsupported_extension(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    response = web.app.test_client().post(
        "/", data={"documents": (BytesIO(b"bad"), "payload.exe"), "format": "txt"},
        content_type="multipart/form-data")
    assert response.status_code == 400


def test_json_import_creates_pdf_and_cleans_uploads(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    payload = {"title": "Test", "source": "authorised-test", "expected_page_count": 2,
               "pages": [{"number": 1, "text": "First page."}, {"number": 2, "text": "Second page."}]}
    response = web.app.test_client().post(
        "/", data={"documents": (BytesIO(json.dumps(payload).encode()), "pages.json"), "format": "pdf"},
        content_type="multipart/form-data")
    assert response.status_code == 200
    filename = _download_name(response)
    download = web.app.test_client().get("/download/" + filename)
    assert download.status_code == 200 and download.data.startswith(b"%PDF-")
    assert not list((tmp_path / "uploads").iterdir())


def test_multi_image_upload_creates_image_pdf_in_selection_order(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    response = web.app.test_client().post(
        "/", data={"documents": [(_png("red"), "page_10.png"), (_png("green"), "page_2.png"),
                                  (_png("blue"), "page_1.png")], "format": "image-pdf"},
        content_type="multipart/form-data")
    assert response.status_code == 200
    filename = _download_name(response)
    import fitz
    with fitz.open(stream=web.app.test_client().get("/download/" + filename).data, filetype="pdf") as pdf:
        assert len(pdf) == 3
        pix = pdf[0].get_pixmap()
        from PIL import Image
        first = Image.frombytes("RGB", [pix.width, pix.height], pix.samples)
        assert first.getpixel((pix.width // 2, pix.height // 2))[0] > 150
    assert not list((tmp_path / "uploads").iterdir())


def test_multi_upload_rejects_mixed_types(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    response = web.app.test_client().post(
        "/", data={"documents": [(BytesIO(b"bad"), "file.pdf"), (_png("red"), "page.png")],
                  "format": "txt"}, content_type="multipart/form-data")
    assert response.status_code == 400
    assert b"image pages only" in response.data


def test_error_messages_do_not_reflect_untrusted_html(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    response = web.app.test_client().post(
        "/", data={"documents": [(BytesIO(b"bad"), "<script>.exe")], "format": "txt"},
        content_type="multipart/form-data")
    assert response.status_code == 400
    assert b"<script>.exe" not in response.data


def test_image_pdf_rejects_pdf_input(tmp_path, monkeypatch):
    _paths(tmp_path, monkeypatch)
    response = web.app.test_client().post(
        "/", data={"documents": (BytesIO(b"%PDF-fake"), "source.pdf"), "format": "image-pdf"},
        content_type="multipart/form-data")
    assert response.status_code == 400
    assert b"image files" in response.data
