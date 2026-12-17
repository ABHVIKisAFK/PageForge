"""Command-line interface for local document OCR and conversion."""
import argparse
from pathlib import Path
import sys
import tempfile
from urllib.parse import urlparse

from .engine.ingestion import read_pdf, read_image, download_public_pdf, IngestionError, IMAGE_SUFFIXES
from .engine.batch import batch_convert
from .engine.quality import assess_document
from .engine.doctor import diagnose
from .engine.page_import import read_page_export, PageImportError
from .engine.visual import read_image_sequence, VisualSequenceError
from .engine.phone_capture import capture_viewer, PhoneCaptureError
from .engine.html_import import read_saved_html, HTMLImportError
from .exporters.txt import export_txt
from .exporters.json_export import export_json
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf
from .exporters.original_pdf import export_original_pdf

EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}


def _default_output(source: Path, fmt: str) -> Path:
    downloads = Path.home() / "storage" / "downloads"
    if downloads.is_dir():
        folder = downloads / "Scribd2Text"
    else:
        folder = Path("output")
    return folder / f"{source.stem}.{fmt}"


def build_parser():
    parser = argparse.ArgumentParser(
        prog="scribd2text",
        description="Local-first OCR and document conversion. No API key or cloud AI required.",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    extract = sub.add_parser("extract", help="Extract text from a local PDF/image or direct PDF URL.")
    extract.add_argument("source")
    extract.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    extract.add_argument("-o", "--output")
    extract.add_argument("--no-ocr", action="store_true")
    extract.add_argument("--lang", default="eng")

    visual = sub.add_parser("visual", help="OCR an ordered folder of page images.")
    visual_sub = visual.add_subparsers(dest="visual_command", required=True)
    visual_extract = visual_sub.add_parser("extract", help="Combine local page images into one document.")
    visual_extract.add_argument("source")
    visual_extract.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    visual_extract.add_argument("-o", "--output")
    visual_extract.add_argument("--lang", default="eng")

    image_pdf = sub.add_parser("images-to-pdf", help="Combine local page images into a visual PDF without OCR.")
    image_pdf.add_argument("source", help="Folder containing ordered page images.")
    image_pdf.add_argument("-o", "--output", help="Output PDF path.")

    inspect = sub.add_parser("inspect", help="Check extraction quality without exporting.")
    inspect.add_argument("source")
    inspect.add_argument("--no-ocr", action="store_true")
    inspect.add_argument("--lang", default="eng")

    html_import = sub.add_parser("import-html", help="Import visible text from a locally saved HTML file.")
    html_import.add_argument("source")
    html_import.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    html_import.add_argument("-o", "--output")

    imported = sub.add_parser("import-pages", help="Rebuild a document from an approved page-text JSON export.")
    imported.add_argument("source")
    imported.add_argument("-f", "--format", choices=EXPORTERS, default="pdf")
    imported.add_argument("-o", "--output")

    phone = sub.add_parser("phone", help="Capture visible authorised pages from an Android browser using Shizuku.")
    phone_sub = phone.add_subparsers(dest="phone_command", required=True)
    phone_capture = phone_sub.add_parser("capture", help="Open a Scribd URL, scroll visible pages and OCR them locally.")
    phone_capture.add_argument("url")
    phone_capture.add_argument("-o", "--output", help="TXT output path; a matching original-view PDF is also created.")
    phone_capture.add_argument("--lang", default="eng")
    phone_capture.add_argument("--max-screens", type=int, default=250)
    phone_capture.add_argument("--scroll-wait", type=float, default=3.0)

    doctor = sub.add_parser("doctor", help="Check installed packages and OCR support.")

    batch = sub.add_parser("batch", help="Convert supported files in a folder.")
    batch.add_argument("input_dir")
    batch.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    batch.add_argument("-o", "--output-dir", default="output")
    batch.add_argument("-r", "--recursive", action="store_true")
    batch.add_argument("--no-ocr", action="store_true")
    batch.add_argument("--lang", default="eng")
    batch.add_argument("--resume", action="store_true")

    return parser


def main(argv=None):
    args = build_parser().parse_args(argv)
    try:
        if args.command == "images-to-pdf":
            source_dir = Path(args.source)
            if not source_dir.is_dir():
                raise ValueError(f"Image folder does not exist: {source_dir}")
            images = [
                path for path in source_dir.iterdir()
                if path.is_file() and path.suffix.lower() in IMAGE_SUFFIXES
            ]
            output = Path(args.output) if args.output else _default_output(
                Path(source_dir.name), "pdf"
            )
            export_original_pdf(images, output)
            print(f"Done: {output.resolve()}")
            print(f"Original image pages: {len(images)} | OCR: not run")
            return 0

        if args.command == "phone":
            def report_progress(screen, segments):
                print(f"Captured screen {screen} · {segments} text segment(s)", flush=True)

            output = Path(args.output) if args.output else (
                Path.home() / "storage" / "downloads" / "Scribd2Text" / "scribd-document.txt"
            )
            if output.suffix.lower() != ".txt":
                output = output.with_suffix(".txt")
            output.parent.mkdir(parents=True, exist_ok=True)
            original_output = output.with_suffix(".pdf")
            with tempfile.TemporaryDirectory(prefix="scribd2text-original-pages-") as capture_dir:
                doc = capture_viewer(
                    args.url, language=args.lang, max_screens=args.max_screens,
                    scroll_wait=args.scroll_wait, progress=report_progress,
                    original_pages_dir=capture_dir,
                )
                export_original_pdf(Path(capture_dir).glob("*.png"), original_output)
                # Derive TXT from the finished visual PDF, keeping that PDF intact.
                pdf_document = read_pdf(original_output, language=args.lang, dpi=180)
                export_txt(pdf_document, output)
            print(f"Editable text file: {output.resolve()}")
            print(f"Original-view PDF: {original_output.resolve()}")
            print(f"Screen segments: {len(doc.pages)} | Characters: {len(doc.text)}")
            labels = doc.metadata.get("viewer_page_labels") or []
            print(f"Detected viewer page labels: {', '.join(labels) if labels else 'not detected'}")
            page_check = doc.metadata.get("page_sequence_check", {})
            if page_check.get("missing_labels"):
                print(f"Possible missing viewer pages: {page_check['missing_labels']}")
            else:
                print(f"Page sequence check: {page_check.get('status', 'not available')}")
            print(f"Capture stopped: {doc.metadata.get('stop_reason', 'unknown')}")
            return 0

        if args.command == "doctor":
            report = diagnose()
            for check in report["checks"]:
                print(f"[{check['status'].upper()}] {check['name']}: {check['detail']}")
            print(f"Required components missing: {report['required_missing']}")
            return 1 if report["required_missing"] else 0

        if args.command == "visual":
            doc = read_image_sequence(args.source, language=args.lang)
            output = Path(args.output) if args.output else _default_output(Path(doc.title), args.format)
            EXPORTERS[args.format](doc, output)
            print(f"Done: {output.resolve()}")
            print(f"Pages OCRed: {len(doc.pages)} | Characters: {len(doc.text)}")
            for page in doc.pages:
                confidence = f" | confidence {page.confidence:.0%}" if page.confidence is not None else ""
                print(f"  Page {page.number}: {len(page.text)} characters{confidence}")
            return 0

        if args.command == "import-html":
            doc = read_saved_html(args.source)
            output = Path(args.output) if args.output else _default_output(Path(args.source), args.format)
            EXPORTERS[args.format](doc, output)
            print(f"Done: {output.resolve()}")
            print(f"Characters imported: {len(doc.text)}")
            print("Source: locally saved HTML; no network requests were made.")
            return 0

        if args.command == "import-pages":
            doc = read_page_export(args.source)
            output = Path(args.output) if args.output else _default_output(Path(args.source), args.format)
            EXPORTERS[args.format](doc, output)
            print(f"Done: {output.resolve()}")
            print(f"Pages verified: {len(doc.pages)} | Characters: {len(doc.text)}")
            return 0

        if args.command == "batch":
            result = batch_convert(
                args.input_dir, args.output_dir, args.format,
                args.recursive, not args.no_ocr, args.lang, args.resume,
            )
            print(
                f"Batch complete: {result['succeeded']}/{result['total']} succeeded; "
                f"{result['failed']} failed; {result['skipped']} skipped."
            )
            if result["manifest"]:
                print(f"Resume manifest: {result['manifest']}")
            for item in result["results"]:
                detail = item.get("output") or item.get("error") or item.get("reason", "")
                print(f"[{item['status'].upper()}] {item['source']} -> {detail}")
            return 1 if result["failed"] else 0

        raw_source = args.source
        downloaded = None
        temporary_directory = None
        try:
            parsed = urlparse(raw_source)
            if parsed.scheme:
                if parsed.scheme.lower() != "https":
                    raise IngestionError("Only HTTPS direct PDF URLs are accepted.")
                temporary_directory = tempfile.TemporaryDirectory(prefix="scribd2text-")
                downloaded = download_public_pdf(raw_source, Path(temporary_directory.name) / "source.pdf")
                source = downloaded
            else:
                source = Path(raw_source)
            if not source.is_file():
                raise IngestionError(f"Input file not found: {source}")

            if source.suffix.lower() == ".pdf":
                doc = read_pdf(source, ocr=not getattr(args, "no_ocr", False),
                               language=args.lang)
            else:
                doc = read_image(source, language=args.lang)

            if args.command == "inspect":
                report = assess_document(doc)
                print(f"Pages: {report.page_count} | Pages with text: {report.pages_with_text}")
                print(f"Empty pages: {report.empty_pages if report.empty_pages else 'none'}")
                print(
                    "Low-confidence OCR pages: "
                    f"{report.low_confidence_pages if report.low_confidence_pages else 'none'}"
                )
                for warning in report.warnings:
                    print(f"Warning: {warning}")
                return 0

            output = Path(args.output) if args.output else _default_output(source, args.format)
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
            if temporary_directory is not None:
                temporary_directory.cleanup()

    except (IngestionError, PageImportError, VisualSequenceError, PhoneCaptureError, HTMLImportError, OSError, ValueError, RuntimeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
