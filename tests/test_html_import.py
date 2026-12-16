from pathlib import Path

import pytest

from scribd2text.engine.html_import import HTMLImportError, read_saved_html


def test_imports_visible_text_and_title(tmp_path):
    source = tmp_path / "notes.html"
    source.write_text(
        """<!doctype html><html><head><title>Study Notes</title>
        <style>.hidden { display:none }</style></head><body>
        <meta name="description" content="metadata"><nav>Navigation</nav><main><input type="hidden" value="x"><h1>Chapter One</h1>
        <p>First paragraph &amp; second sentence.</p>
        <div hidden>Hidden text</div>
        <div style="display:none">CSS hidden text</div>
        <script>secretScriptValue()</script>
        <ul><li>First point</li><li>Second point</li></ul>
        </main><footer>Footer text</footer></body></html>""",
        encoding="utf-8",
    )

    doc = read_saved_html(source)

    assert doc.title == "Study Notes"
    assert "Chapter One" in doc.text
    assert "First paragraph & second sentence." in doc.text
    assert "First point" in doc.text
    assert "Navigation" not in doc.text
    assert "Hidden text" not in doc.text
    assert "CSS hidden text" not in doc.text
    assert "secretScriptValue" not in doc.text
    assert doc.metadata["network_access"] is False
    assert len(doc.pages) == 1


def test_rejects_missing_or_empty_html(tmp_path):
    with pytest.raises(HTMLImportError):
        read_saved_html(tmp_path / "missing.html")

    empty = tmp_path / "empty.html"
    empty.write_text("<html><body><script>not visible</script></body></html>")
    with pytest.raises(HTMLImportError):
        read_saved_html(empty)


def test_rejects_oversized_html(tmp_path):
    source = tmp_path / "large.html"
    source.write_bytes(b"x" * (25 * 1024 * 1024 + 1))
    with pytest.raises(HTMLImportError, match="25 MB"):
        read_saved_html(source)
