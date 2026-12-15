from PIL import Image
from scribd2text.engine.ocr import preprocess_image

def test_preprocess_converts_to_grayscale_and_upscales_small_images():
    source = Image.new("RGB", (200, 100), "white")
    result = preprocess_image(source)
    assert result.mode == "L"
    assert max(result.size) > max(source.size)
