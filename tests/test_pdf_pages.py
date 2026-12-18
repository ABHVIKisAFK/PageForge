import fitz
from PIL import Image
import pytest

from scribd2text.engine.pdf_pages import export_pdf_pages, PDFPageRenderError


def _make_pdf(path):
    doc = fitz.open()
    first = doc.new_page(width=144, height=288)
    first.insert_text((20, 30), "Portrait page")
    second = doc.new_page(width=288, height=144)
    second.insert_text((20, 30), "Landscape page")
    second.set_rotation(90)
    doc.save(path)
    doc.close()


def test_pdf_pages_render_in_order_and_keep_page_orientation(tmp_path):
    source = tmp_path / "source.pdf"
    output = tmp_path / "images"
    _make_pdf(source)

    files = export_pdf_pages(source, output, dpi=144)

    assert [path.name for path in files] == ["page_0001.png", "page_0002.png"]
    with Image.open(files[0]) as first, Image.open(files[1]) as second:
        assert first.size == (288, 576)
        # The second PDF page has a 90-degree rotation applied.
        assert second.size == (288, 576)


def test_pdf_pages_can_render_jpeg_with_quality_setting(tmp_path):
    source = tmp_path / "source.pdf"
    _make_pdf(source)

    files = export_pdf_pages(source, tmp_path / "jpeg", image_format="jpg", dpi=96, quality=75)

    assert len(files) == 2
    assert all(path.suffix == ".jpg" for path in files)
    with Image.open(files[0]) as image:
        assert image.format == "JPEG"


@pytest.mark.parametrize("kwargs, message", [
    ({"image_format": "webp"}, "PNG or JPEG"),
    ({"dpi": 40}, "72 to 600"),
    ({"quality": 0}, "1 to 100"),
])
def test_pdf_pages_reject_invalid_options(tmp_path, kwargs, message):
    source = tmp_path / "source.pdf"
    _make_pdf(source)
    with pytest.raises(PDFPageRenderError, match=message):
        export_pdf_pages(source, tmp_path / "images", **kwargs)


def test_pdf_pages_refuses_to_overwrite_existing_images(tmp_path):
    source = tmp_path / "source.pdf"
    output = tmp_path / "images"
    _make_pdf(source)
    output.mkdir()
    existing = output / "page_0001.png"
    existing.write_bytes(b"keep me")

    with pytest.raises(PDFPageRenderError, match="Refusing to overwrite"):
        export_pdf_pages(source, output)

    assert existing.read_bytes() == b"keep me"
    assert not (output / "page_0002.png").exists()


def test_pdf_pages_rejects_missing_pdf(tmp_path):
    with pytest.raises(PDFPageRenderError, match="PDF not found"):
        export_pdf_pages(tmp_path / "missing.pdf", tmp_path / "images")
