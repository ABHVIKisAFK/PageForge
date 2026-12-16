"""Bowmark's remote Scribd MCP integration.

This client exposes Bowmark search, metadata, Q&A and its documented full-text
reader for documents the caller owns or is authorised to reproduce.
"""
from __future__ import annotations

import asyncio
import json
import os
import re
from contextlib import asynccontextmanager
from dataclasses import dataclass
from typing import Any
from urllib.parse import urlparse

BOWMARK_SCRIBD_MCP_URL = "https://api.bowmark.ai/mcp/site/scribd"


class BowmarkError(RuntimeError):
    """Raised when the Bowmark MCP service cannot complete a request."""


def document_id_from_url(value: str) -> str:
    """Extract a numeric Scribd document ID from a URL or accept an ID."""
    value = str(value).strip()
    if value.isdigit():
        return value
    parsed = urlparse(value)
    if parsed.scheme not in {"http", "https"} or parsed.hostname not in {
        "scribd.com", "www.scribd.com", "m.scribd.com"
    }:
        raise ValueError("Enter a Scribd document URL or numeric document ID.")
    match = re.search(r"/document/(\d+)(?:/|$)", parsed.path)
    if not match:
        raise ValueError("The URL does not contain a Scribd document ID.")
    return match.group(1)


def _document_text_arguments(tool: Any, document: str | int) -> dict[str, str]:
    """Build the call arguments from the tool's advertised MCP input schema."""
    schema = getattr(tool, "inputSchema", None) or {}
    properties = schema.get("properties", {}) if isinstance(schema, dict) else {}
    required = schema.get("required", []) if isinstance(schema, dict) else []
    preferred = ("document_id", "id", "document", "scribd_url", "url")
    key = next((name for name in preferred if name in properties), None)
    if key is None and len(required) == 1 and required[0] in properties:
        key = required[0]
    if key is None:
        raise BowmarkError(
            "Bowmark's getDocumentText schema has no recognised document identifier argument. "
            "Run 'scribd2text bowmark tools' and check the service schema."
        )
    value = str(document)
    if key in {"scribd_url", "url"} and value.isdigit():
        value = f"https://www.scribd.com/document/{value}"
    return {key: value}


def _document_download_arguments(tool: Any, document: str | int, file_format: str = "pdf") -> dict[str, str]:
    """Build downloadDocument arguments from its advertised MCP schema."""
    schema = getattr(tool, "inputSchema", None) or {}
    properties = schema.get("properties", {}) if isinstance(schema, dict) else {}
    required = schema.get("required", []) if isinstance(schema, dict) else []
    document_key = next((name for name in ("document", "document_id", "id", "url") if name in properties), None)
    if document_key is None and len(required) == 1 and required[0] in properties:
        document_key = required[0]
    if document_key is None:
        raise BowmarkError("Bowmark's downloadDocument schema has no recognised document argument.")
    value = str(document)
    if document_key == "url" and value.isdigit():
        value = f"https://www.scribd.com/document/{value}"
    arguments = {document_key: value}
    if "format" in properties:
        arguments["format"] = file_format
    return arguments


def _unwrap_bowmark_envelope(value: Any) -> Any:
    """Unwrap Bowmark's {ok, status, result, logs, error} response envelope."""
    while (
        isinstance(value, dict)
        and "result" in value
        and ("ok" in value or "status" in value)
    ):
        value = value["result"]
    return value


def _decode_result(result: Any) -> Any:
    if getattr(result, "isError", False):
        details = []
        for item in getattr(result, "content", []) or []:
            if getattr(item, "text", None):
                details.append(item.text)
        raise BowmarkError("Bowmark returned an error: " + ("; ".join(details) or "unknown error"))
    structured = getattr(result, "structuredContent", None)
    if structured is not None:
        return structured
    values = []
    for item in getattr(result, "content", []) or []:
        text = getattr(item, "text", None)
        if text is not None:
            try:
                values.append(json.loads(text))
            except (TypeError, ValueError):
                values.append(text)
    if len(values) == 1:
        return values[0]
    return values


@dataclass
class BowmarkScribdClient:
    """Small async MCP client. Authentication is optional and read from env."""

    url: str = BOWMARK_SCRIBD_MCP_URL
    api_key: str | None = None

    def __post_init__(self) -> None:
        if self.api_key is None:
            self.api_key = os.getenv("BOWMARK_API_KEY") or None

    @asynccontextmanager
    async def _session(self):
        try:
            from mcp import ClientSession
            from mcp.client.streamable_http import streamablehttp_client
        except ImportError as exc:
            raise BowmarkError(
                "MCP support is not installed. Re-run install_termux.sh or install the 'bowmark' extra."
            ) from exc

        headers = {"Authorization": f"Bearer {self.api_key}"} if self.api_key else None
        try:
            async with streamablehttp_client(self.url, headers=headers) as (read_stream, write_stream, _):
                async with ClientSession(read_stream, write_stream) as session:
                    await session.initialize()
                    yield session
        except BowmarkError:
            raise
        except Exception as exc:
            raise BowmarkError(f"Could not connect to Bowmark Scribd MCP: {exc}") from exc

    async def list_tools(self) -> list[dict[str, str]]:
        async with self._session() as session:
            result = await session.list_tools()
            return [
                {"name": tool.name, "description": tool.description or ""}
                for tool in result.tools
            ]

    async def _call(self, aliases: tuple[str, ...], arguments: dict[str, Any]) -> Any:
        async with self._session() as session:
            result = await session.list_tools()
            available = {tool.name.lower(): tool.name for tool in result.tools}
            selected = next((available[name.lower()] for name in aliases if name.lower() in available), None)
            if selected is None:
                raise BowmarkError(
                    f"Bowmark does not expose the expected tool ({', '.join(aliases)}). "
                    f"Available tools: {', '.join(sorted(available.values()))}"
                )
            return _unwrap_bowmark_envelope(_decode_result(await session.call_tool(selected, arguments)))

    async def search_documents(self, query: str) -> Any:
        return await self._call(("searchDocuments", "search_documents", "scribd_search_documents"), {"query": query})

    async def get_document(self, document: str | int) -> Any:
        return await self._call(("getDocument", "get_document", "scribd_get_document"), {"document": str(document)})

    async def get_document_text(self, document: str | int) -> Any:
        """Read full text, matching the argument name advertised by MCP tools/list."""
        aliases = {"getdocumenttext", "get_document_text", "scribd_get_document_text"}
        async with self._session() as session:
            result = await session.list_tools()
            tool = next((item for item in result.tools if item.name.lower() in aliases), None)
            if tool is None:
                available = ", ".join(sorted(item.name for item in result.tools))
                raise BowmarkError(
                    "Bowmark does not expose getDocumentText. Available tools: " + available
                )
            arguments = _document_text_arguments(tool, document)
            return _unwrap_bowmark_envelope(_decode_result(await session.call_tool(tool.name, arguments)))

    async def download_document(self, document: str | int, file_format: str = "pdf") -> Any:
        """Request the original file; callers must reject Bowmark's text-only fallback."""
        aliases = {"downloaddocument", "download_document", "scribd_download_document"}
        async with self._session() as session:
            result = await session.list_tools()
            tool = next((item for item in result.tools if item.name.lower() in aliases), None)
            if tool is None:
                available = ", ".join(sorted(item.name for item in result.tools))
                raise BowmarkError("Bowmark does not expose downloadDocument. Available tools: " + available)
            arguments = _document_download_arguments(tool, document, file_format)
            return _decode_result(await session.call_tool(tool.name, arguments))

    async def ask_document(self, document: str | int, question: str) -> Any:
        return await self._call(("askDocument", "ask_document", "scribd_ask_document"), {
            "document": str(document), "question": question
        })


def run_sync(awaitable):
    """Run an async operation from the synchronous CLI."""
    try:
        asyncio.get_running_loop()
    except RuntimeError:
        return asyncio.run(awaitable)
    raise BowmarkError("Cannot run the synchronous CLI from an active asyncio event loop.")
