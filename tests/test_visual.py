from PIL import Image
import pytest

from scribd2text.engine.visual import read_image_sequence, VisualSequenceError


def _image(path, color):
    Image.new("RGB", (80, 100), color).save(path)


def test_sequences_images_by_natural_filename_order(tmp_path, monkeypatch):
    _image(tmp_path / "page_10.png", "white")
    _image(tmp_path / "page_2.png", "black")
    calls = []

    def fake_read_image(path, language="eng"):
        calls.append(Path(path).name)
        from scribd2text.models import Document, Page
        return Document(Path(path).stem, str(path), [Page(1, Path(path).stem, "ocr", 0.9)])

    from pathlib import Path
    monkeypatch.setattr("scribd2text.engine.visual.read_image", fake_read_image)
    doc = read_image_sequence(tmp_path)
    assert calls == ["page_2.png", "page_10.png"]
    assert [p.number for p in doc.pages] == [1, 2]


def test_rejects_duplicate_images(tmp_path):
    _image(tmp_path / "page_1.png", "white")
    (tmp_path / "page_2.png").write_bytes((tmp_path / "page_1.png").read_bytes())
    with pytest.raises(VisualSequenceError, match="Duplicate page image"):
        read_image_sequence(tmp_path)


def test_rejects_empty_folder(tmp_path):
    with pytest.raises(VisualSequenceError, match="No page images"):
        read_image_sequence(tmp_path)
