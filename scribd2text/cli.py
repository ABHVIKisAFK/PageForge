"""Command-line interface."""
import argparse
from pathlib import Path
import sys
from .engine.ingestion import read_pdf, read_image, IngestionError
from .exporters.txt import export_txt
from .exporters.json_export import export_json
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf

def main(argv=None):
    parser = argparse.ArgumentParser(prog="scribd2text", description="Extract and convert documents you can access.")
    sub = parser.add_subparsers(dest="command", required=True)
    ex = sub.add_parser("extract", help="Extract a local PDF or image.")
    ex.add_argument("source")
    ex.add_argument("-f", "--format", choices=["txt", "docx", "pdf", "json"], default="txt")
    ex.add_argument("-o", "--output")
    ex.add_argument("--no-ocr", action="store_true")
    ex.add_argument("--lang", default="eng", help="Tesseract language code, e.g. eng or hin")
    args = parser.parse_args(argv)
    try:
        source = Path(args.source)
        if not source.exists():
            parser.error("Input must be a local file. For remote files, first obtain a directly accessible PDF through an authorised route.")
        if source.suffix.lower() == ".pdf":
            doc = read_pdf(source, ocr=not args.no_ocr, language=args.lang)
        else:
            doc = read_image(source, language=args.lang)
        exporters = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}
        output = Path(args.output) if args.output else Path("output") / f"{source.stem}.{args.format}"
        exporters[args.format](doc, output)
        print(f"Done: {output.resolve()}")
        print(f"Pages: {len(doc.pages)} | Characters: {len(doc.text)}")
        for page in doc.pages:
            if page.warnings: print(f"Page {page.number} warning: {'; '.join(page.warnings)}")
        return 0
    except (IngestionError, OSError, ValueError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1

if __name__ == "__main__":
    raise SystemExit(main())
