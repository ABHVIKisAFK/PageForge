from pathlib import Path
from scribd2text.engine.batch import batch_convert

def test_batch_reports_empty_directory(tmp_path):
    result = batch_convert(tmp_path, tmp_path / "out")
    assert result["total"] == 0
    assert result["succeeded"] == 0
    assert result["failed"] == 0

def test_batch_rejects_missing_directory(tmp_path):
    missing = tmp_path / "missing"
    try:
        batch_convert(missing, tmp_path / "out")
    except ValueError as exc:
        assert "does not exist" in str(exc)
    else:
        raise AssertionError("Expected missing directory to fail")
