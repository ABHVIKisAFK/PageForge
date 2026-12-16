"""Batch conversion with an optional crash-safe resume manifest."""
import hashlib
import json
import os
from pathlib import Path
from ..engine.ingestion import read_pdf, read_image, IMAGE_SUFFIXES
from ..exporters.txt import export_txt
from ..exporters.docx import export_docx
from ..exporters.pdf import export_pdf
from ..exporters.json_export import export_json

EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}
SUPPORTED = IMAGE_SUFFIXES | {".pdf"}
MANIFEST_NAME = ".scribd2text-batch.json"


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
    if ai_correct:
        from .ai_corrector import correct_document
        doc = correct_document(doc)
    destination = Path(output_dir) / f"{source.stem}.{fmt}"
    if destination.exists():
        suffix = hashlib.sha256(str(source.resolve()).encode()).hexdigest()[:8]
        destination = Path(output_dir) / f"{source.stem}_{suffix}.{fmt}"
    return EXPORTERS[fmt](doc, destination)


def _file_signature(path: Path) -> dict:
    stat = path.stat()
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return {"size": stat.st_size, "mtime_ns": stat.st_mtime_ns,
            "sha256": digest.hexdigest()}


def _write_manifest(path: Path, data: dict) -> None:
    """Atomically replace the manifest so an interruption cannot half-write it."""
    temporary = path.with_name(path.name + ".tmp")
    with temporary.open("w", encoding="utf-8") as stream:
        json.dump(data, stream, ensure_ascii=False, indent=2)
        stream.flush()
        os.fsync(stream.fileno())
    temporary.replace(path)


def _load_manifest(path: Path) -> dict:
    if not path.exists():
        return {"version": 1, "entries": {}}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"Could not read resume manifest {path}: {exc}") from exc
    if not isinstance(data, dict) or data.get("version") != 1 or not isinstance(data.get("entries"), dict):
        raise ValueError(f"Unsupported or invalid resume manifest: {path}")
    return data


def batch_convert(input_dir: str | Path, output_dir: str | Path, fmt: str = "txt",
                  recursive: bool = False, ocr: bool = True, language: str = "eng",
                  ai_correct: bool = False, resume: bool = False) -> dict:
    root = Path(input_dir).resolve()
    if not root.is_dir():
        raise ValueError(f"Input directory does not exist: {root}")
    if fmt not in EXPORTERS:
        raise ValueError(f"Unsupported export format: {fmt}")
    output_root = Path(output_dir).resolve()
    output_root.mkdir(parents=True, exist_ok=True)
    manifest_path = output_root / MANIFEST_NAME
    manifest = _load_manifest(manifest_path) if resume else {"version": 1, "entries": {}}

    iterator = root.rglob("*") if recursive else root.iterdir()
    files = []
    for path in iterator:
        if not path.is_file() or path.suffix.lower() not in SUPPORTED:
            continue
        resolved = path.resolve()
        # Never ingest our own exports when output is nested inside the input.
        if resolved == output_root or output_root in resolved.parents:
            continue
        files.append(path)
    files.sort()

    results = []
    entries = manifest["entries"]
    for source in files:
        relative = source.resolve().relative_to(root).as_posix()
        signature = _file_signature(source)
        key = f"{relative}|{fmt}|{language}|ocr={int(ocr)}|ai={int(ai_correct)}"
        previous = entries.get(key, {}) if resume else {}
        previous_output = output_root / previous["output"] if previous.get("output") else None
        if (
            resume
            and previous.get("status") == "ok"
            and previous.get("signature") == signature
            and previous_output is not None
            and previous_output.is_file()
        ):
            results.append({"source": str(source), "output": str(previous_output),
                            "status": "skipped", "reason": "already completed"})
            continue

        try:
            output = convert_file(source, output_root, fmt, ocr, language, ai_correct)
            entries[key] = {"status": "ok", "signature": signature,
                            "output": output.resolve().relative_to(output_root).as_posix()}
            results.append({"source": str(source), "output": str(output), "status": "ok"})
        except Exception as exc:
            entries[key] = {"status": "error", "signature": signature, "output": None,
                            "error": str(exc)}
            results.append({"source": str(source), "output": None, "status": "error",
                            "error": str(exc)})
        if resume:
            _write_manifest(manifest_path, manifest)

    if resume:
        _write_manifest(manifest_path, manifest)
    succeeded = sum(item["status"] in ("ok", "skipped") for item in results)
    return {
        "total": len(results),
        "succeeded": succeeded,
        "failed": sum(item["status"] == "error" for item in results),
        "skipped": sum(item["status"] == "skipped" for item in results),
        "results": results,
        "manifest": str(manifest_path) if resume else None,
    }
