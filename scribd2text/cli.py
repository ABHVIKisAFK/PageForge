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
from .engine.reconstruction import document_from_bowmark_text, ReconstructionError\nfrom .exporters.reconstructed import export_reconstructed_pdf, export_reconstructed_docx\nfrom .exporters.txt import export_txt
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
    bowmark_extract = bowmark_sub.add_parser(
        "extract", help="Export full text for documents you own or have permission to reproduce."
    )
    bowmark_extract.add_argument("documents", nargs="+", help="One or more Scribd URLs or numeric document IDs.")
    bowmark_extract.add_argument("--output-dir", default=None, help="Output folder; defaults to Android Downloads when available.")
    bowmark_extract.add_argument("--rights-confirmed", action="store_true", required=True,
                                 help="Confirm you own the content or have permission to reproduce it.")
    bowmark_extract.add_argument("-f", "--format", choices=EXPORTERS, default="pdf", help="Reconstructed output format.")\n    bowmark_extract.add_argument("--overwrite", action="store_true", help="Replace existing output files.")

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
            if args.bowmark_command == "extract":
                output_dir = Path(args.output_dir) if args.output_dir else (
                    Path.home() / "storage" / "downloads" / "Scribd2Text"
                    if (Path.home() / "storage" / "downloads").is_dir() else Path("output")
                )
                output_dir.mkdir(parents=True, exist_ok=True)
                completed = 0
                failed = 0
                for raw_document in args.documents:
                    try:
                        document_id = document_id_from_url(raw_document)
                        payload = run_sync(client.get_document_text(document_id))
                        doc = document_from_bowmark_text(payload, document_id)
                        safe_title = "".join(ch if ch.isalnum() or ch in " ._-" else "_" for ch in doc.title).strip(" .")
                        safe_title = safe_title[:100] or f"scribd-{document_id}"
                        output = output_dir / f"{safe_title}-{document_id}.{args.format}"
                        if output.exists() and not args.overwrite:
                            raise BowmarkError(f"Output already exists: {output} (use --overwrite to replace it).")
                        if args.format == "pdf":
                            export_reconstructed_pdf(doc, output)
                        elif args.format == "docx":
                            export_reconstructed_docx(doc, output)
                        else:
                            EXPORTERS[args.format](doc, output)
                        print(
                            f"[OK] {document_id} -> {output} "
                            f"({len(doc.pages)} source page(s), {len(doc.text)} characters; "
                            f"layout: {doc.metadata['layout_source']})"
                        )
                        completed += 1
                    except (BowmarkError, ReconstructionError, OSError, ValueError) as exc:
                        print(f"[FAILED] {raw_document}: {exc}", file=sys.stderr)
                        failed += 1
                print(f"Bulk text export: {completed} succeeded, {failed} failed.")
                return 1 if failed else 0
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
    except (IngestionError, PageImportError, BowmarkError, ReconstructionError, OSError, ValueError, RuntimeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
