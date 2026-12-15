"""Optional OCR using the system Tesseract executable."""
from PIL import Image, ImageOps, ImageEnhance

class OCRError(RuntimeError):
    pass

def preprocess_image(image: Image.Image) -> Image.Image:
    """Normalize contrast and resolution while retaining the original content."""
    image = ImageOps.exif_transpose(image).convert("L")
    image = ImageOps.autocontrast(image)
    image = ImageEnhance.Contrast(image).enhance(1.15)
    # Very small images often OCR poorly; enlarge them without cropping.
    if max(image.size) < 1400:
        scale = min(2.0, 1400 / max(image.size))
        image = image.resize((int(image.width * scale), int(image.height * scale)), Image.Resampling.LANCZOS)
    return image

def image_to_text(image, language: str = "eng") -> tuple[str, float | None]:
    try:
        import pytesseract
        from pytesseract import Output
    except ImportError as exc:
        raise OCRError("Install OCR support with: pip install 'scribd2text[ocr]'") from exc

    prepared = preprocess_image(image)
    try:
        data = pytesseract.image_to_data(prepared, lang=language, output_type=Output.DICT)
        text = pytesseract.image_to_string(prepared, lang=language)
    except Exception as exc:
        raise OCRError("Tesseract could not run. Install Tesseract and the requested language data.") from exc
    scores = []
    for raw in data.get("conf", []):
        try:
            score = float(raw)
            if score >= 0:
                scores.append(score)
        except (TypeError, ValueError):
            pass
    confidence = sum(scores) / len(scores) / 100.0 if scores else None
    return text, confidence
