from PIL import Image
import fitz

from scribd2text.cli import main


def test_images_to_pdf_cli_exports_local_images_without_ocr(tmp_path):
    source = tmp_path / "pages"
    source.mkdir()
    Image.new("RGB", (32, 48), "red").save(source / "page_1.png")
    Image.new("RGB", (32, 48), "blue").save(source / "page_2.png")
    output = tmp_path / "result.pdf"

    result = main(["images-to-pdf", str(source), "--output", str(output)])

    assert result == 0
    with fitz.open(output) as pdf:
        assert len(pdf) == 2


def test_images_to_pdf_cli_rejects_missing_folder(tmp_path, capsys):
    result = main(["images-to-pdf", str(tmp_path / "missing"), "--output", str(tmp_path / "x.pdf")])
    assert result == 1
    assert "Image folder does not exist" in capsys.readouterr().err
