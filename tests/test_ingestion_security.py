import pytest
from types import SimpleNamespace

from scribd2text.engine import ingestion


PUBLIC_IP = "93.184.216.34"


def _public_dns(monkeypatch):
    monkeypatch.setattr(
        ingestion.socket,
        "getaddrinfo",
        lambda *args, **kwargs: [(None, None, None, None, (PUBLIC_IP, 443))],
    )


def _response_peer(ip=PUBLIC_IP):
    return SimpleNamespace(
        _connection=SimpleNamespace(
            sock=SimpleNamespace(getpeername=lambda: (ip, 443))
        )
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
        raw = _response_peer()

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
        assert kwargs["proxies"] == {"http": "", "https": ""}
        return Response()

    monkeypatch.setattr(ingestion.requests, "get", fake_get)
    target = ingestion.download_public_pdf(
        "https://example.test/document.pdf", tmp_path / "out.pdf"
    )
    assert target.read_bytes() == pdf_bytes


def test_rejects_connected_ip_different_from_validated_dns(tmp_path, monkeypatch):
    _public_dns(monkeypatch)

    class Response:
        status_code = 200
        url = "https://example.test/document.pdf"
        headers = {"Content-Type": "application/pdf"}
        raw = _response_peer("127.0.0.1")

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def raise_for_status(self):
            return None

        def iter_content(self, chunk_size):
            raise AssertionError("response body must not be read")

    monkeypatch.setattr(ingestion.requests, "get", lambda *a, **k: Response())
    target = tmp_path / "out.pdf"
    with pytest.raises(ingestion.IngestionError, match="Connected server IP"):
        ingestion.download_public_pdf("https://example.test/document.pdf", target)
    assert not target.exists()


def test_fails_closed_when_transport_peer_is_unavailable(tmp_path, monkeypatch):
    _public_dns(monkeypatch)

    class Response:
        status_code = 200
        url = "https://example.test/document.pdf"
        headers = {"Content-Type": "application/pdf"}
        raw = SimpleNamespace()

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def raise_for_status(self):
            return None

        def iter_content(self, chunk_size):
            raise AssertionError("response body must not be read")

    monkeypatch.setattr(ingestion.requests, "get", lambda *a, **k: Response())
    with pytest.raises(ingestion.IngestionError, match="Could not verify"):
        ingestion.download_public_pdf("https://example.test/document.pdf", tmp_path / "out.pdf")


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


def test_url_validation_is_service_agnostic(monkeypatch):
    _public_dns(monkeypatch)
    parsed, addresses = ingestion._validate_public_pdf_url("https://files.example.test/document")
    assert parsed.hostname == "files.example.test"
    assert addresses == frozenset({ingestion.ipaddress.ip_address(PUBLIC_IP)})
