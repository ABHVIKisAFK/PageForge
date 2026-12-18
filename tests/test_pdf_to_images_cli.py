import fitz
from PIL import Image

from scribd2text.cli import main


def _pdf(path):
    doc = fitz.open()
    doc.new_page(width=72, height=144)
    doc.new_page(width=144, height=72)
    doc.save(path)
    doc.close()


def test_pdf_to_images_cli_exports_one_ordered_png_per_page(tmp_path, capsys):
    source = tmp_path / "source.pdf"
    output = tmp_path / "pages"
    _pdf(source)

    result = main(["pdf-to-images", str(source), "--output-dir", str(output), "--dpi", "144"])

    assert result == 0
    assert [p.name for p in sorted(output.iterdir())] == ["page_0001.png", "page_0002.png"]
    with Image.open(output / "page_0001.png") as first:
        assert first.size == (144, 288)
    assert "Pages rendered: 2" in capsys.readouterr().out


def test_pdf_to_images_cli_supports_jpeg(tmp_path):
    source = tmp_path / "source.pdf"
    _pdf(source)
    output = tmp_path / "pages"

    result = main(["pdf-to-images", str(source), "--output-dir", str(output),
                   "--format", "jpeg", "--quality", "72"])

    assert result == 0
    assert len(list(output.glob("*.jpg"))) == 2


def test_pdf_to_images_cli_reports_invalid_dpi(tmp_path, capsys):
    source = tmp_path / "source.pdf"
    _pdf(source)

    result = main(["pdf-to-images", str(source), "--output-dir", str(tmp_path / "pages"),
                   "--dpi", "20"])

    assert result == 1
    assert "72 to 600" in capsys.readouterr().err
