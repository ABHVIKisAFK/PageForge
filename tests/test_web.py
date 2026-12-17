import pytest

flask = pytest.importorskip("flask")
from scribd2text import web

def test_home_page_is_available():
    response = web.app.test_client().get("/")
    assert response.status_code == 200
    assert b"PageForge" in response.data

def test_url_only_form_does_not_require_file_upload():
    import re

    response = web.app.test_client().get("/")
    match = re.search(rb'<input[^>]*type="file"[^>]*>', response.data)
    assert match
    assert b"required" not in match.group(0)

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
    match = re.search(rb"/download/([0-9a-f]{32}[.]pdf)", response.data)
    assert match
    download = web.app.test_client().get("/download/" + match.group(1).decode())
    assert download.status_code == 200
    assert download.data.startswith(b"%PDF-")

def test_direct_public_pdf_url_is_processed_locally(tmp_path, monkeypatch):
    from io import BytesIO
    import fitz

    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")

    def fake_download(url, destination):
        assert url == "https://files.example.test/sample.pdf"
        destination.parent.mkdir(parents=True, exist_ok=True)
        pdf = fitz.open()
        page = pdf.new_page()
        page.insert_text((72, 72), "A direct public PDF test document.")
        pdf.save(destination)
        pdf.close()
        return destination

    monkeypatch.setattr(web, "download_public_pdf", fake_download)
    response = web.app.test_client().post(
        "/",
        data={"url": "https://files.example.test/sample.pdf", "format": "txt"},
    )
    assert response.status_code == 200
    assert b"Conversion complete" in response.data
    assert list((tmp_path / "output").glob("*.txt"))
    assert not list((tmp_path / "uploads").glob("*"))


def test_web_requires_exactly_one_source(tmp_path, monkeypatch):
    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    response = web.app.test_client().post("/", data={"url": "https://files.example.test/a.pdf"})
    assert response.status_code == 400



def test_multi_image_upload_runs_ordered_page_pipeline(tmp_path, monkeypatch):
    from io import BytesIO
    from scribd2text.models import Document, Page

    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    seen = {}

    def fake_sequence(folder, language="eng"):
        files = sorted(path.name for path in folder.iterdir())
        seen["files"] = files
        return Document("two pages", str(folder), [
            Page(1, "first page", "ocr"),
            Page(2, "second page", "ocr"),
        ])

    monkeypatch.setattr(web, "read_image_sequence", fake_sequence)
    response = web.app.test_client().post(
        "/",
        data={
            "documents": [
                (BytesIO(b"image one"), "page_1.png"),
                (BytesIO(b"image two"), "page_2.png"),
            ],
            "format": "txt",
        },
        content_type="multipart/form-data",
    )
    assert response.status_code == 200
    assert "0001_page_1.png" in seen["files"][0]
    assert "0002_page_2.png" in seen["files"][1]
    assert list((tmp_path / "output").glob("*.txt"))
    assert not list((tmp_path / "uploads").iterdir())


def test_multi_upload_rejects_mixed_pdf_and_images(tmp_path, monkeypatch):
    from io import BytesIO

    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    response = web.app.test_client().post(
        "/",
        data={
            "documents": [
                (BytesIO(b"not really a pdf"), "file.pdf"),
                (BytesIO(b"image"), "page.png"),
            ],
            "format": "txt",
        },
        content_type="multipart/form-data",
    )
    assert response.status_code == 400
    assert b"image pages only" in response.data


def test_error_messages_escape_uploaded_filename_html(tmp_path, monkeypatch):
    from io import BytesIO

    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    response = web.app.test_client().post(
        "/",
        data={
            "documents": [
                (BytesIO(b"payload"), "<script>.exe"),
            ],
            "format": "txt",
        },
        content_type="multipart/form-data",
    )
    assert response.status_code == 400
    assert b"<script>alert(1)</script>" not in response.data


def test_phone_prepare_opens_only_scribd_links(monkeypatch):
    from types import SimpleNamespace

    calls = []
    monkeypatch.setattr(web.shutil, "which", lambda name: "/usr/bin/termux-open-url")
    monkeypatch.setattr(
        web.subprocess, "run",
        lambda args, **kwargs: calls.append(args) or SimpleNamespace(returncode=0, stderr=""),
    )
    client = web.app.test_client()
    response = client.post(
        "/phone/prepare",
        json={"url": "https://www.scribd.com/document/123/example"},
    )
    assert response.status_code == 200
    assert calls[0][1] == "https://www.scribd.com/document/123/example"

    rejected = client.post("/phone/prepare", json={"url": "https://example.com/file"})
    assert rejected.status_code == 400


def test_phone_start_runs_local_capture_and_exports(tmp_path, monkeypatch):
    from types import SimpleNamespace
    from scribd2text.models import Document, Page

    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    def fake_capture(*args, **kwargs):
        from PIL import Image
        from pathlib import Path
        capture_dir = Path(kwargs["original_pages_dir"])
        capture_dir.mkdir(parents=True, exist_ok=True)
        Image.new("RGB", (64, 96), "white").save(capture_dir / "screen_0001.png")
        return Document(
            "captured", "https://www.scribd.com/document/123/example",
            [Page(1, "captured text", "android_screen_ocr")],
            {"page_sequence_check": {"status": "page numbers not detected"},
             "original_capture_pages": 1},
        )
    monkeypatch.setattr(web, "capture_viewer", fake_capture)
    monkeypatch.setattr(
        web, "read_pdf",
        lambda path, language="eng", dpi=180: Document(
            "captured", str(path), [Page(1, "captured text", "ocr")]
        ),
    )

    class ImmediateThread:
        def __init__(self, target, args, daemon):
            self.target, self.args = target, args

        def start(self):
            self.target(*self.args)

    monkeypatch.setattr(web.threading, "Thread", ImmediateThread)
    client = web.app.test_client()
    response = client.post(
        "/phone/start",
        json={
            "url": "https://www.scribd.com/document/123/example",
            "lang": "eng",
        },
    )
    assert response.status_code == 200
    job_id = response.json["job_id"]
    state = client.get(f"/phone/status/{job_id}")
    assert state.status_code == 200
    assert state.json["status"] == "complete"
    assert state.json["characters"] == len("captured text")
    assert state.json["original_pages"] == 1
    assert state.json["download_txt"].endswith(".txt")
    assert state.json["download_pdf"].endswith(".pdf")
    assert (tmp_path / "output" / f"{job_id}.txt").is_file()
    original_pdf = tmp_path / "output" / f"{job_id}.pdf"
    assert original_pdf.is_file()
    assert original_pdf.read_bytes().startswith(b"%PDF-")



def test_phone_calibration_status_reports_shizuku_timeout_as_service_unavailable(monkeypatch):
    from scribd2text.engine.phone_capture import PhoneCaptureError

    def fail_screen_size():
        raise PhoneCaptureError("Shizuku command failed: Request timeout")

    monkeypatch.setattr(web, "_screen_size", fail_screen_size)
    response = web.app.test_client().get("/phone/calibration-status")
    assert response.status_code == 503
    assert response.json["shizuku_unavailable"] is True
    assert "Request timeout" in response.json["error"]



def test_multi_image_upload_can_create_image_preserving_pdf(tmp_path, monkeypatch):
    from io import BytesIO
    from PIL import Image
    import fitz

    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")

    def png_bytes(colour):
        buffer = BytesIO()
        Image.new("RGB", (48, 64), colour).save(buffer, format="PNG")
        buffer.seek(0)
        return buffer

    response = web.app.test_client().post(
        "/",
        data={
            "documents": [
                (png_bytes("red"), "page_1.png"),
                (png_bytes("green"), "page_2.png"),
                (png_bytes("blue"), "page_3.png"),
            ],
            "format": "image-pdf",
        },
        content_type="multipart/form-data",
    )
    assert response.status_code == 200
    assert b"PDF created" in response.data
    import re
    match = re.search(rb"/download/([0-9a-f]{32}[.]pdf)", response.data)
    assert match
    downloaded = web.app.test_client().get("/download/" + match.group(1).decode())
    assert downloaded.status_code == 200
    with fitz.open(stream=downloaded.data, filetype="pdf") as pdf:
        assert len(pdf) == 3


def test_image_preserving_pdf_rejects_direct_pdf_url(tmp_path, monkeypatch):
    monkeypatch.setattr(web, "UPLOADS", tmp_path / "uploads")
    monkeypatch.setattr(web, "OUTPUTS", tmp_path / "output")
    response = web.app.test_client().post(
        "/",
        data={"url": "https://files.example.test/file.pdf", "format": "image-pdf"},
    )
    assert response.status_code == 400
    assert b"local image files" in response.data
