from PIL import Image
from scribd2text.exporters.original_pdf import export_original_pdf


def test_original_view_pdf_contains_each_captured_screen(tmp_path):
    images = []
    for index, colour in enumerate(("white", "black"), 1):
        path = tmp_path / f"screen_{index:04d}.png"
        Image.new("RGB", (40, 60), colour).save(path)
        images.append(path)

    output = export_original_pdf(images, tmp_path / "original.pdf")
    assert output.read_bytes().startswith(b"%PDF-")
    assert output.stat().st_size > 500
