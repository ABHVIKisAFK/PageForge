from io import BytesIO
from pathlib import Path

import fitz
import pytest

pytest.importorskip("flask")
from scribd2text import web
from scribd2text import viewer


def _pdf():
    doc = fitz.open()
    for text in ("First page", "Second page"):
        page = doc.new_page()
        page.insert_text((72, 72), text)
    data = doc.tobytes()
    doc.close()
    return data


def test_viewer_upload_and_page_render(tmp_path, monkeypatch):
    monkeypatch.setattr(viewer, "SESSION_ROOT", tmp_path)
    client = web.app.test_client()
    response = client.post("/viewer", data={"pdf": (BytesIO(_pdf()), "sample.pdf")},
                           content_type="multipart/form-data", follow_redirects=True)
    assert response.status_code == 200
    assert b"Reverse wheel left/right" in response.data
    assert b"Page snap" in response.data
    assert b"touchend" not in response.data
    token = next(p.stem for p in tmp_path.glob("*.pdf"))
    page = client.get(f"/viewer/{token}/page/1")
    assert page.status_code == 200
    assert page.mimetype == "image/png"
    assert page.data.startswith(b"\x89PNG")


def test_viewer_rejects_non_pdf(tmp_path, monkeypatch):
    monkeypatch.setattr(viewer, "SESSION_ROOT", tmp_path)
    response = web.app.test_client().post(
        "/viewer", data={"pdf": (BytesIO(b"not pdf"), "bad.pdf")},
        content_type="multipart/form-data")
    assert response.status_code == 400


def test_viewer_rejects_bad_token():
    assert web.app.test_client().get("/viewer/../page/1").status_code in (404, 308)


def test_viewer_rejects_oversized_upload(tmp_path, monkeypatch):
    monkeypatch.setattr(viewer, "SESSION_ROOT", tmp_path)
    monkeypatch.setattr(viewer, "MAX_PDF_BYTES", 8)
    response = web.app.test_client().post(
        "/viewer", data={"pdf": (BytesIO(_pdf()), "sample.pdf")},
        content_type="multipart/form-data")
    assert response.status_code == 413
    assert list(tmp_path.iterdir()) == []
