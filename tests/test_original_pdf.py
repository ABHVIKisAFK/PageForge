from PIL import Image
import fitz

from scribd2text.exporters.original_pdf import export_original_pdf


def test_original_view_pdf_contains_each_page(tmp_path):
    images = []
    for index, colour in enumerate(("white", "black"), 1):
        path = tmp_path / f"screen_{index:04d}.png"
        Image.new("RGB", (40, 60), colour).save(path)
        images.append(path)

    output = export_original_pdf(images, tmp_path / "original.pdf")
    assert output.read_bytes().startswith(b"%PDF-")
    with fitz.open(output) as pdf:
        assert len(pdf) == 2


def test_image_pdf_uses_natural_page_order(tmp_path):
    colours = {
        "page_1.png": (255, 0, 0),
        "page_2.png": (0, 255, 0),
        "page_10.png": (0, 0, 255),
    }
    for name, colour in colours.items():
        Image.new("RGB", (80, 80), colour).save(tmp_path / name)

    output = export_original_pdf(
        [tmp_path / "page_10.png", tmp_path / "page_2.png", tmp_path / "page_1.png"],
        tmp_path / "ordered.pdf",
    )
    with fitz.open(output) as pdf:
        assert len(pdf) == 3
        rendered = []
        for page in pdf:
            pix = page.get_pixmap()
            image = Image.frombytes("RGB", (pix.width, pix.height), pix.samples)
            rendered.append(image.getpixel((pix.width // 2, pix.height // 2)))
        assert rendered[0][0] > rendered[0][1] and rendered[0][0] > rendered[0][2]
        assert rendered[1][1] > rendered[1][0] and rendered[1][1] > rendered[1][2]
        assert rendered[2][2] > rendered[2][0] and rendered[2][2] > rendered[2][1]


def test_original_pdf_rejects_empty_input(tmp_path):
    try:
        export_original_pdf([], tmp_path / "empty.pdf")
    except ValueError as exc:
        assert "No page images" in str(exc)
    else:
        raise AssertionError("Expected an empty image sequence to be rejected")


def test_original_pdf_preserves_each_page_aspect_ratio(tmp_path):
    wide = tmp_path / "page_1_wide.png"
    tall = tmp_path / "page_2_tall.png"
    Image.new("RGB", (200, 100), "red").save(wide)
    Image.new("RGB", (100, 200), "blue").save(tall)
    output = export_original_pdf([wide, tall], tmp_path / "aspect.pdf")
    with fitz.open(output) as pdf:
        assert round(pdf[0].rect.width / pdf[0].rect.height, 2) == 2.0
        assert round(pdf[1].rect.width / pdf[1].rect.height, 2) == 0.5


def test_failed_export_does_not_leave_partial_pdf(tmp_path):
    good = tmp_path / "page_1.png"
    bad = tmp_path / "page_2.png"
    Image.new("RGB", (40, 60), "white").save(good)
    bad.write_bytes(b"not an image")
    target = tmp_path / "partial.pdf"
    try:
        export_original_pdf([good, bad], target)
    except Exception:
        pass
    else:
        raise AssertionError("Expected invalid image to fail")
    assert not target.exists()
    assert not list(tmp_path.glob(".partial-*.pdf"))
