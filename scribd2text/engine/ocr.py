"""Optional OCR using the system Tesseract executable."""
class OCRError(RuntimeError):
    pass

def image_to_text(image, language: str = "eng") -> tuple[str, float | None]:
    try:
        import pytesseract
        from pytesseract import Output
        data = pytesseract.image_to_data(image, lang=language, output_type=Output.DICT)
        text = pytesseract.image_to_string(image, lang=language)
    except ImportError as exc:
        raise OCRError("Install OCR support with: pip install 'scribd2text[ocr]'") from exc
    except Exception as exc:
        raise OCRError("Tesseract could not run. Install Tesseract and the requested language data.") from exc
    scores = []
    for raw in data.get("conf", []):
        try:
            score = float(raw)
            if score >= 0: scores.append(score)
        except (TypeError, ValueError):
            pass
    return text, (sum(scores) / len(scores) / 100.0 if scores else None)
