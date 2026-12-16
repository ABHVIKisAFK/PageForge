import pytest

from scribd2text.integrations.bowmark_mcp import (
    BowmarkScribdClient,
    document_id_from_url,
    _decode_result,
    _document_text_arguments,
    _document_download_arguments,
    _unwrap_bowmark_envelope,
)




def test_unwraps_bowmark_api_response_envelope():
    payload = {
        "ok": True,
        "status": "ok",
        "result": {"id": 809322199, "isViewRestricted": True},
        "logs": [],
        "error": None,
    }
    assert _unwrap_bowmark_envelope(payload) == {
        "id": 809322199, "isViewRestricted": True
    }

def test_document_id_from_scribd_url():
    assert document_id_from_url("https://www.scribd.com/document/809322199/Next-Topper-Dpp") == "809322199"


def test_document_id_accepts_numeric_id():
    assert document_id_from_url("809322199") == "809322199"


@pytest.mark.parametrize("value", [
    "https://example.com/document/123/title",
    "https://scribd.com/document/not-a-number/title",
    "file:///document/123/title",
])
def test_document_id_rejects_invalid_input(value):
    with pytest.raises(ValueError):
        document_id_from_url(value)


def test_client_reads_optional_key_from_environment(monkeypatch):
    monkeypatch.setenv("BOWMARK_API_KEY", "test-placeholder")
    client = BowmarkScribdClient()
    assert client.api_key == "test-placeholder"
    assert client.url == "https://api.bowmark.ai/mcp/site/scribd"


def test_result_decodes_json_text():
    class Text:
        text = '{"title":"Example"}'
    class Result:
        isError = False
        structuredContent = None
        content = [Text()]
    assert _decode_result(Result()) == {"title": "Example"}


def test_result_returns_structured_content_first():
    class Result:
        isError = False
        structuredContent = {"ok": True}
        content = []
    assert _decode_result(Result()) == {"ok": True}


def test_document_text_arguments_follow_advertised_mcp_schema():
    class Tool:
        inputSchema = {
            "type": "object",
            "properties": {"document_id": {"type": "string"}},
            "required": ["document_id"],
        }

    assert _document_text_arguments(Tool(), 12345) == {"document_id": "12345"}


def test_document_text_arguments_convert_id_to_url_when_schema_requires_url():
    class Tool:
        inputSchema = {
            "type": "object",
            "properties": {"url": {"type": "string"}},
            "required": ["url"],
        }

    assert _document_text_arguments(Tool(), 12345) == {
        "url": "https://www.scribd.com/document/12345"
    }


def test_document_text_arguments_reject_unknown_schema():
    from scribd2text.integrations.bowmark_mcp import BowmarkError

    class Tool:
        inputSchema = {"type": "object", "properties": {"query": {"type": "string"}}}

    with pytest.raises(BowmarkError, match="no recognised document identifier"):
        _document_text_arguments(Tool(), 12345)


def test_document_download_arguments_follow_live_tool_schema():
    class Tool:
        inputSchema = {
            "type": "object",
            "properties": {
                "document": {"type": ["string", "number"]},
                "format": {"type": "string"},
            },
            "required": ["document"],
        }

    assert _document_download_arguments(Tool(), 12345, "pdf") == {
        "document": "12345",
        "format": "pdf",
    }


def test_bowmark_bulk_extract_writes_text_files(tmp_path, monkeypatch):
    import asyncio
    from scribd2text import cli

    class FakeClient:
        async def get_document(self, document):
            return {"id": int(document), "title": "My authorised notes", "isViewRestricted": False}

        async def get_document_text(self, document):
            return {
                "id": int(document),
                "title": "My authorised notes",
                "text": "First page text\\n\\nSecond page text",
                "paragraphCount": 2,
            }

    monkeypatch.setattr(cli, "BowmarkScribdClient", FakeClient)
    result = cli.main([
        "bowmark", "extract", "12345", "67890", "--rights-confirmed",
        "--output-dir", str(tmp_path), "--format", "txt",
    ])
    assert result == 0
    first = tmp_path / "My authorised notes-12345.txt"
    second = tmp_path / "My authorised notes-67890.txt"
    exported = first.read_text(encoding="utf-8")
    assert "My authorised notes" in exported
    assert "First page text" in exported
    assert "Second page text" in exported
    assert second.is_file()


def test_bowmark_bulk_extract_requires_rights_confirmation(tmp_path):
    from scribd2text import cli
    with pytest.raises(SystemExit):
        cli.main(["bowmark", "extract", "12345", "--output-dir", str(tmp_path)])


def test_bowmark_bulk_extract_does_not_overwrite_by_default(tmp_path, monkeypatch):
    from scribd2text import cli

    class FakeClient:
        async def get_document(self, document):
            return {"id": int(document), "title": "Existing", "isViewRestricted": False}

        async def get_document_text(self, document):
            return {"id": int(document), "title": "Existing", "text": "new", "paragraphCount": 1}

    monkeypatch.setattr(cli, "BowmarkScribdClient", FakeClient)
    target = tmp_path / "Existing-12345.txt"
    target.write_text("keep", encoding="utf-8")
    result = cli.main([
        "bowmark", "extract", "12345", "--rights-confirmed", "--output-dir", str(tmp_path), "--format", "txt"
    ])
    assert result == 1
    assert target.read_text(encoding="utf-8") == "keep"
