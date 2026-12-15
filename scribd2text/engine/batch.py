"""Batch conversion helpers for directories of accessible files."""
from pathlib import Path
from ..engine.ingestion import read_pdf, read_image, IMAGE_SUFFIXES
from ..exporters.txt import export_txt
from ..exporters.docx import export_docx
from ..exporters.pdf import export_pdf
from ..exporters.json_export import export_json

EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}
SUPPORTED = IMAGE_SUFFIXES | {".pdf"}

def convert_file(source: str | Path, output_dir: str | Path, fmt: str = "txt",
                 ocr: bool = True, language: str = "eng", ai_correct: bool = False) -> Path:
    source = Path(source)
    if fmt not in EXPORTERS:
        raise ValueError(f"Unsupported export format: {fmt}")
    if source.suffix.lower() == ".pdf":
        doc = read_pdf(source, ocr=ocr, language=language)
    elif source.suffix.lower() in IMAGE_SUFFIXES:
        doc = read_image(source, language=language)
    else:
        raise ValueError(f"Unsupported input type: {source.suffix}")
    if ai_correct:\n        from .ai_corrector import correct_document\n        doc = correct_document(doc)\n    destination = Path(output_dir) / f"{source.stem}.{fmt}"
    # Avoid overwriting when different input folders contain the same basename.
    if destination.exists():
        destination = Path(output_dir) / f"{source.stem}_{abs(hash(str(source.resolve()))) & 0xffffffff:08x}.{fmt}"
    return EXPORTERS[fmt](doc, destination)

def batch_convert(input_dir: str | Path, output_dir: str | Path, fmt: str = "txt",
                  recursive: bool = False, ocr: bool = True, language: str = "eng", ai_correct: bool = False) -> dict:
    root = Path(input_dir)
    if not root.is_dir():
        raise ValueError(f"Input directory does not exist: {root}")
    iterator = root.rglob("*") if recursive else root.iterdir()
    files = sorted(p for p in iterator if p.is_file() and p.suffix.lower() in SUPPORTED)
    results = []
    for source in files:
        try:
            output = convert_file(source, output_dir, fmt, ocr, language, ai_correct)
            results.append({"source": str(source), "output": str(output), "status": "ok"})
        except Exception as exc:
            results.append({"source": str(source), "output": None, "status": "error", "error": str(exc)})
    return {"total": len(results), "succeeded": sum(r["status"] == "ok" for r in results),
            "failed": sum(r["status"] == "error" for r in results), "results": results}
