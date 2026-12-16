"""Command-line interface."""
import argparse
import json
from pathlib import Path
import sys
from urllib.parse import urlparse

from .engine.ingestion import read_pdf, read_image, download_public_pdf, IngestionError
from .engine.batch import batch_convert
from .engine.ai_corrector import correct_document
from .engine.quality import assess_document
from .engine.doctor import diagnose
from .engine.page_import import read_page_export, PageImportError
from .integrations.bowmark_mcp import (
    BowmarkScribdClient, BowmarkError, document_id_from_url, run_sync,
)
from .exporters.txt import export_txt
from .exporters.json_export import export_json
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf

EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}


def main(argv=None):
    parser = argparse.ArgumentParser(prog="scribd2text", description="Extract and convert documents you can access.")
    sub = parser.add_subparsers(dest="command", required=True)
    ex = sub.add_parser("extract", help="Extract a local PDF/image or a directly accessible PDF URL.")
    ex.add_argument("source")
    ex.add_argument("-f", "--format", choices=EXPORTERS, default="txt")
    ex.add_argument("-o", "--output")
    ex.add_argument("--no-ocr", action="store_true")
    ex.add_argument("--lang", default="eng")
    ex.add_argument("--ai-correct", action="store_true",
                    help="Opt in to send extracted page text to your configured AI provider for proofreading.")

    inspect = sub.add_parser("inspect", help="Extract and report document quality without exporting.")
    inspect.add_argument("source")
    inspect.add_argument("--no-ocr", action="store_true")
    inspect.add_argument("--lang", default="eng")

    imported = sub.add_parser("import-pages", help="Build a document from an authorised page-text JSON export.")
    imported.add_argument("source", help="JSON export with ordered page text from an approved source.")
    imported.add_argument("-f", "--format", choices=EXPORTERS, default="pdf")
    imported.add_argument("-o", "--output")

    bowmark = sub.add_parser("bowmark", help="Use Bowmark's Scribd MCP service for search, metadata and Q&A.")
    bowmark_sub = bowmark.add_subparsers(dest="bowmark_command", required=True)
    bowmark_sub.add_parser("tools", help="List tools exposed by the connected Bowmark MCP server.")
    bowmark_search = bowmark_sub.add_parser("search", help="Search public Scribd document listings.")
    bowmark_search.add_argument("query")
    bowmark_inspect = bowmark_sub.add_parser("inspect", help="Read metadata for a Scribd document.")
    bowmark_inspect.add_argument("document", help="Scribd URL or numeric document ID.")
    bowmark_ask = bowmark_sub.add_parser("ask", help="Ask a question about a Scribd document.")
    bowmark_ask.add_argument("document", help="Scribd URL or numeric document ID.")
    bowmark_ask.add_argument("question")

    doctor = sub.add_parser("doctor", help="Check required packages and optional OCR/web support.")

    batch = sub.add_parser("batch", help="Convert all supported files in a directory.")
    batch.add_argument("input_dir")
    batch.add_argument("-f", "--format", choices=EXPORTERS, default="txt")
    batch.add_argument("-o", "--output-dir", default="output")
    batch.add_argument("-r", "--recursive", action="store_true")
    batch.add_argument("--no-ocr", action="store_true")
    batch.add_argument("--lang", default="eng")
    batch.add_argument("--ai-correct", action="store_true")
    batch.add_argument("--resume", action="store_true",
                       help="Save progress and skip completed, unchanged files on rerun.")

    args = parser.parse_args(argv)
    try:
        if args.command == "bowmark":
            client = BowmarkScribdClient()
            if args.bowmark_command == "tools":
                result = run_sync(client.list_tools())
            elif args.bowmark_command == "search":
                result = run_sync(client.search_documents(args.query))
            elif args.bowmark_command == "inspect":
                document_id = document_id_from_url(args.document)
                result = run_sync(client.get_document(document_id))
            else:
                document_id = document_id_from_url(args.document)
                result = run_sync(client.ask_document(document_id, args.question))
            print(json.dumps(result, ensure_ascii=False, indent=2, default=str))
            return 0
        if args.command == "import-pages":
            doc = read_page_export(args.source)
            if args.output:
                output = Path(args.output)
            else:
                downloads = Path.home() / "storage" / "downloads" / "Scribd2Text"
                output_dir = downloads if downloads.parent.is_dir() else Path("output")
                output = output_dir / f"{Path(args.source).stem}.{args.format}"
            EXPORTERS[args.format](doc, output)
            print(f"Done: {output.resolve()}")
            print(f"Pages verified: {len(doc.pages)} | Characters: {len(doc.text)}")
            return 0

        if args.command == "doctor":
            report = diagnose()
            for check in report["checks"]:
                print(f"[{check['status'].upper()}] {check['name']}: {check['detail']}")
            print(f"Required components missing: {report['required_missing']}")
            return 1 if report["required_missing"] else 0

        if args.command == "batch":
            result = batch_convert(args.input_dir, args.output_dir, args.format,
                                   args.recursive, not args.no_ocr, args.lang,
                                   args.ai_correct, args.resume)
            print(f"Batch complete: {result['succeeded']}/{result['total']} succeeded; "
                  f"{result['failed']} failed; {result['skipped']} skipped.")
            if result["manifest"]:
                print(f"Resume manifest: {result['manifest']}")
            for item in result["results"]:
                detail = item.get("output") or item.get("error") or item.get("reason", "")
                print(f"[{item['status'].upper()}] {item['source']} -> {detail}")
            return 1 if result["failed"] else 0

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

            if args.command == "inspect":
                report = assess_document(doc)
                print(f"Pages: {report.page_count} | Pages with text: {report.pages_with_text}")
                print(f"Empty pages: {report.empty_pages if report.empty_pages else 'none'}")
                print(f"Low-confidence OCR pages: {report.low_confidence_pages if report.low_confidence_pages else 'none'}")
                for warning in report.warnings:
                    print(f"Warning: {warning}")
                return 0

            if args.ai_correct:
                doc = correct_document(doc)
            output = Path(args.output) if args.output else Path("output") / f"{source.stem}.{args.format}"
            EXPORTERS[args.format](doc, output)
            print(f"Done: {output.resolve()}")
            print(f"Pages: {len(doc.pages)} | Characters: {len(doc.text)}")
            for page in doc.pages:
                if page.warnings:
                    print(f"Page {page.number} warning: {'; '.join(page.warnings)}")
            return 0
        finally:
            if downloaded is not None:
                downloaded.unlink(missing_ok=True)
    except (IngestionError, PageImportError, BowmarkError, OSError, ValueError, RuntimeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
