import pytest

from scribd2text.integrations.bowmark_mcp import (
    BowmarkScribdClient,
    document_id_from_url,
    _decode_result,
)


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


def test_document_text_tool_uses_exact_bowmark_tool_and_argument():
    import asyncio

    class FakeClient(BowmarkScribdClient):
        async def _call(self, aliases, arguments):
            assert aliases[0] == "getDocumentText"
            assert arguments == {"document": "12345"}
            return {"id": 12345, "title": "Owned notes", "text": "Page one\\n\\nPage two", "paragraphCount": 2}

    result = asyncio.run(FakeClient().get_document_text(12345))
    assert result["paragraphCount"] == 2
    assert "Page two" in result["text"]
