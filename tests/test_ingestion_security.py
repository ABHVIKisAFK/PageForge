import pytest

from scribd2text.engine import ingestion


def _public_dns(monkeypatch):
    monkeypatch.setattr(
        ingestion.socket,
        "getaddrinfo",
        lambda *args, **kwargs: [(None, None, None, None, ("93.184.216.34", 443))],
    )


def test_rejects_localhost_before_request(tmp_path, monkeypatch):
    called = False

    def fake_get(*args, **kwargs):
        nonlocal called
        called = True
        raise AssertionError("network request must not happen")

    monkeypatch.setattr(ingestion.requests, "get", fake_get)
    with pytest.raises(ingestion.IngestionError):
        ingestion.download_public_pdf("https://localhost/document.pdf", tmp_path / "x.pdf")
    assert not called


def test_rejects_private_dns_answer(tmp_path, monkeypatch):
    monkeypatch.setattr(
        ingestion.socket,
        "getaddrinfo",
        lambda *args, **kwargs: [(None, None, None, None, ("192.168.1.10", 443))],
    )
    with pytest.raises(ingestion.IngestionError, match="non-public"):
        ingestion.download_public_pdf("https://example.test/document.pdf", tmp_path / "x.pdf")


def test_rejects_redirects_and_removes_partial_file(tmp_path, monkeypatch):
    _public_dns(monkeypatch)

    class Redirect:
        status_code = 302
        url = "https://example.test/document.pdf"
        headers = {}

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def raise_for_status(self):
            return None

    monkeypatch.setattr(ingestion.requests, "get", lambda *a, **k: Redirect())
    target = tmp_path / "x.pdf"
    with pytest.raises(ingestion.IngestionError, match="redirect"):
        ingestion.download_public_pdf("https://example.test/document.pdf", target)
    assert not target.exists()


def test_downloads_valid_public_pdf(tmp_path, monkeypatch):
    _public_dns(monkeypatch)
    pdf_bytes = b"%PDF-1.4 test"

    class Response:
        status_code = 200
        url = "https://example.test/document.pdf"
        headers = {"Content-Type": "application/pdf"}

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def raise_for_status(self):
            return None

        def iter_content(self, chunk_size):
            yield pdf_bytes

    def fake_get(url, **kwargs):
        assert kwargs["allow_redirects"] is False
        return Response()

    monkeypatch.setattr(ingestion.requests, "get", fake_get)
    target = ingestion.download_public_pdf(
        "https://example.test/document.pdf", tmp_path / "out.pdf"
    )
    assert target.read_bytes() == pdf_bytes


@pytest.mark.parametrize(
    "url",
    [
        "http://example.com/a.pdf",
        "https://user:pass@example.com/a.pdf",
        "https://example.com:8443/a.pdf",
        "file:///etc/passwd",
    ],
)
def test_rejects_unsafe_url_forms(url):
    with pytest.raises(ingestion.IngestionError):
        ingestion._validate_public_pdf_url(url)


def test_scribd_page_url_is_rejected_as_non_pdf():
    with pytest.raises(ingestion.IngestionError, match="Scribd page URLs"):
        ingestion._validate_public_pdf_url("https://www.scribd.com/document/12345/example")
