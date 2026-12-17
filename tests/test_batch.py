from pathlib import Path
import json
import pytest

from scribd2text.engine import batch


def _fake_converter(source, output_dir, fmt="txt", ocr=True, language="eng"):
    target = Path(output_dir) / f"{Path(source).stem}.{fmt}"
    target.write_text(f"converted:{Path(source).read_text()}", encoding="utf-8")
    return target


def test_batch_reports_empty_directory(tmp_path):
    result = batch.batch_convert(tmp_path, tmp_path / "out")
    assert result["total"] == 0
    assert result["succeeded"] == 0
    assert result["failed"] == 0


def test_batch_rejects_missing_directory(tmp_path):
    with pytest.raises(ValueError, match="does not exist"):
        batch.batch_convert(tmp_path / "missing", tmp_path / "out")


def test_resume_skips_completed_unchanged_files(tmp_path, monkeypatch):
    source = tmp_path / "docs" / "one.pdf"
    source.parent.mkdir()
    source.write_text("first")
    monkeypatch.setattr(batch, "convert_file", _fake_converter)

    first = batch.batch_convert(source.parent, tmp_path / "out", resume=True)
    assert first["succeeded"] == 1
    assert first["skipped"] == 0
    assert Path(first["manifest"]).is_file()

    second = batch.batch_convert(source.parent, tmp_path / "out", resume=True)
    assert second["succeeded"] == 1
    assert second["skipped"] == 1
    assert second["results"][0]["status"] == "skipped"


def test_resume_reprocesses_changed_source(tmp_path, monkeypatch):
    source = tmp_path / "docs" / "one.pdf"
    source.parent.mkdir()
    source.write_text("first")
    monkeypatch.setattr(batch, "convert_file", _fake_converter)
    out = tmp_path / "out"

    batch.batch_convert(source.parent, out, resume=True)
    source.write_text("changed source")
    result = batch.batch_convert(source.parent, out, resume=True)

    assert result["skipped"] == 0
    assert result["results"][0]["status"] == "ok"


def test_resume_retries_failed_files(tmp_path, monkeypatch):
    source = tmp_path / "docs" / "one.pdf"
    source.parent.mkdir()
    source.write_text("first")
    calls = {"count": 0}

    def flaky(source, output_dir, fmt="txt", ocr=True, language="eng"):
        calls["count"] += 1
        if calls["count"] == 1:
            raise RuntimeError("temporary failure")
        return _fake_converter(source, output_dir, fmt, ocr, language)

    monkeypatch.setattr(batch, "convert_file", flaky)
    first = batch.batch_convert(source.parent, tmp_path / "out", resume=True)
    assert first["failed"] == 1
    second = batch.batch_convert(source.parent, tmp_path / "out", resume=True)
    assert second["succeeded"] == 1
    assert second["failed"] == 0
    assert calls["count"] == 2


def test_resume_rejects_corrupt_manifest(tmp_path):
    source = tmp_path / "docs"
    source.mkdir()
    output = tmp_path / "out"
    output.mkdir()
    (output / batch.MANIFEST_NAME).write_text("{broken", encoding="utf-8")
    with pytest.raises(ValueError, match="resume manifest"):
        batch.batch_convert(source, output, resume=True)


def test_batch_does_not_ingest_nested_output_files(tmp_path, monkeypatch):
    source = tmp_path / "docs"
    source.mkdir()
    (source / "one.pdf").write_text("input")
    out = source / "output"
    monkeypatch.setattr(batch, "convert_file", _fake_converter)
    result = batch.batch_convert(source, out, recursive=True)
    assert result["total"] == 1

def test_resume_uses_content_hash_even_if_timestamp_is_preserved(tmp_path, monkeypatch):
    source = tmp_path / "docs" / "one.pdf"
    source.parent.mkdir()
    source.write_text("first")
    original_stat = source.stat()
    monkeypatch.setattr(batch, "convert_file", _fake_converter)
    output = tmp_path / "out"

    batch.batch_convert(source.parent, output, resume=True)
    source.write_text("other")
    import os
    os.utime(source, ns=(original_stat.st_atime_ns, original_stat.st_mtime_ns))
    result = batch.batch_convert(source.parent, output, resume=True)

    assert result["skipped"] == 0
    assert result["results"][0]["status"] == "ok"


def test_resume_manifest_survives_output_directory_move(tmp_path, monkeypatch):
    source = tmp_path / "docs" / "one.pdf"
    source.parent.mkdir()
    source.write_text("first")
    monkeypatch.setattr(batch, "convert_file", _fake_converter)
    output = tmp_path / "out"

    batch.batch_convert(source.parent, output, resume=True)
    moved = tmp_path / "moved-output"
    output.rename(moved)
    result = batch.batch_convert(source.parent, moved, resume=True)

    assert result["skipped"] == 1

def test_resume_rejects_wrong_manifest_shape(tmp_path):
    source = tmp_path / "docs"
    source.mkdir()
    output = tmp_path / "out"
    output.mkdir()
    (output / batch.MANIFEST_NAME).write_text("[]", encoding="utf-8")
    with pytest.raises(ValueError, match="invalid resume manifest"):
        batch.batch_convert(source, output, resume=True)


def test_batch_skips_symlinks_to_files_outside_input_root(tmp_path, monkeypatch):
    root = tmp_path / "input"
    root.mkdir()
    outside = tmp_path / "outside.pdf"
    outside.write_text("outside")
    link = root / "linked.pdf"
    try:
        link.symlink_to(outside)
    except OSError:
        pytest.skip("Symlinks are unavailable on this platform")
    monkeypatch.setattr(batch, "convert_file", _fake_converter)
    result = batch.batch_convert(root, tmp_path / "out", recursive=True)
    assert result["total"] == 0
