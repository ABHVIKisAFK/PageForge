"""Command-line interface."""
import argparse
from pathlib import Path
import sys
from urllib.parse import urlparse
from .engine.ingestion import read_pdf, read_image, download_public_pdf, IngestionError
from .exporters.txt import export_txt
from .exporters.json_export import export_json
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf

def main(argv=None):
    parser = argparse.ArgumentParser(prog="scribd2text", description="Extract and convert documents you can access.")
    sub = parser.add_subparsers(dest="command", required=True)
    ex = sub.add_parser("extract", help="Extract a local PDF/image or a directly accessible PDF URL.")
    ex.add_argument("source")
    ex.add_argument("-f", "--format", choices=["txt", "docx", "pdf", "json"], default="txt")
    ex.add_argument("-o", "--output")
    ex.add_argument("--no-ocr", action="store_true")
    ex.add_argument("--lang", default="eng", help="Tesseract language code, e.g. eng or hin")
    args = parser.parse_args(argv)
    downloaded = None
    try:
        raw_source = args.source
        if urlparse(raw_source).scheme:
            if urlparse(raw_source).scheme != "https":
                raise IngestionError("Only HTTPS direct PDF URLs are accepted.")
            downloaded = download_public_pdf(raw_source, Path("downloads") / "source.pdf")
            source = downloaded
        else:
            source = Path(raw_source)
        if not source.is_file():
            raise IngestionError(f"Input file not found: {source}")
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
    except (IngestionError, OSError, ValueError, RuntimeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1
    finally:
        if downloaded is not None:
            downloaded.unlink(missing_ok=True)

if __name__ == "__main__":
    raise SystemExit(main())
