"""PageForge command-line interface for local document processing."""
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
from .engine.html_import import read_saved_html, HTMLImportError
from .engine.pdf_pages import export_pdf_pages, PDFPageRenderError
from .exporters.txt import export_txt
from .exporters.json_export import export_json
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf
from .exporters.original_pdf import export_original_pdf

EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}


def _default_output(source, fmt):
    downloads = Path.home() / "storage" / "downloads"
    folder = downloads / "PageForge" if downloads.is_dir() else Path("output")
    return folder / f"{Path(source).stem}.{fmt}"


def build_parser():
    parser = argparse.ArgumentParser(prog="pageforge",
        description="PageForge: local-first image, PDF and OCR tools.")
    sub = parser.add_subparsers(dest="command", required=True)

    extract = sub.add_parser("extract", help="Extract text from a local PDF/image or direct public PDF URL.")
    extract.add_argument("source")
    extract.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    extract.add_argument("-o", "--output")
    extract.add_argument("--no-ocr", action="store_true")
    extract.add_argument("--lang", default="eng")

    pdf_images = sub.add_parser("pdf-to-images",
        help="Render each page of a local PDF as an ordered PNG or JPEG image.")
    pdf_images.add_argument("source")
    pdf_images.add_argument("-o", "--output-dir")
    pdf_images.add_argument("--format", choices=("png", "jpg", "jpeg"), default="png")
    pdf_images.add_argument("--dpi", type=int, default=180, help="Render resolution (72–600 DPI).")
    pdf_images.add_argument("--quality", type=int, default=90,
        help="JPEG quality (1–100); applies only to JPG/JPEG output.")

    visual = sub.add_parser("visual", help="OCR an ordered folder of local page images.")
    visual_sub = visual.add_subparsers(dest="visual_command", required=True)
    visual_extract = visual_sub.add_parser("extract", help="Combine local page images into one text document.")
    visual_extract.add_argument("source")
    visual_extract.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    visual_extract.add_argument("-o", "--output")
    visual_extract.add_argument("--lang", default="eng")

    image_pdf = sub.add_parser("images-to-pdf", help="Combine local page images into a visual PDF without OCR.")
    image_pdf.add_argument("source")
    image_pdf.add_argument("-o", "--output")

    inspect = sub.add_parser("inspect", help="Check extraction quality without exporting.")
    inspect.add_argument("source")
    inspect.add_argument("--no-ocr", action="store_true")
    inspect.add_argument("--lang", default="eng")

    html_import = sub.add_parser("import-html", help="Import visible text from a locally saved HTML file.")
    html_import.add_argument("source")
    html_import.add_argument("-f", "--format", choices=EXPORTERS, default="docx")
    html_import.add_argument("-o", "--output")

    imported = sub.add_parser("import-pages", help="Rebuild a document from page-text JSON.")
    imported.add_argument("source")
    imported.add_argument("-f", "--format", choices=EXPORTERS, default="pdf")
    imported.add_argument("-o", "--output")

    sub.add_parser("doctor", help="Check installed packages and OCR support.")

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
    if argv is None:
        argv = sys.argv[1:]
    if not argv:
        from .interactive import run_search
        return run_search()
    args = build_parser().parse_args(argv)
    try:
        if args.command == "pdf-to-images":
            source = Path(args.source)
            output_dir = Path(args.output_dir) if args.output_dir else _default_output(source, "pages")
            files = export_pdf_pages(source, output_dir, args.format, args.dpi, args.quality)
            print(f"Done: {output_dir.resolve()} | Pages rendered: {len(files)} | "
                  f"Format: {args.format.upper()} | DPI: {args.dpi}")
            return 0

        if args.command == "images-to-pdf":
            folder = Path(args.source)
            if not folder.is_dir():
                raise ValueError(f"Image folder does not exist: {folder}")
            images = [p for p in folder.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_SUFFIXES]
            output = Path(args.output) if args.output else _default_output(folder.name, "pdf")
            export_original_pdf(images, output)
            print(f"Done: {output.resolve()} | Original image pages: {len(images)} | OCR: not run")
            return 0

        if args.command == "doctor":
            report = diagnose()
            for check in report["checks"]:
                print(f"[{check['status'].upper()}] {check['name']}: {check['detail']}")
            print(f"Required components missing: {report['required_missing']}")
            return 1 if report["required_missing"] else 0

        if args.command == "visual":
            document = read_image_sequence(args.source, language=args.lang)
            output = Path(args.output) if args.output else _default_output(document.title, args.format)
            EXPORTERS[args.format](document, output)
            print(f"Done: {output.resolve()} | Pages OCRed: {len(document.pages)} | Characters: {len(document.text)}")
            return 0

        if args.command == "import-html":
            document = read_saved_html(args.source)
            output = Path(args.output) if args.output else _default_output(args.source, args.format)
            EXPORTERS[args.format](document, output)
            print(f"Done: {output.resolve()} | Characters imported: {len(document.text)}")
            return 0

        if args.command == "import-pages":
            document = read_page_export(args.source)
            output = Path(args.output) if args.output else _default_output(args.source, args.format)
            EXPORTERS[args.format](document, output)
            print(f"Done: {output.resolve()} | Pages verified: {len(document.pages)}")
            return 0

        if args.command == "batch":
            result = batch_convert(args.input_dir, args.output_dir, args.format,
                args.recursive, not args.no_ocr, args.lang, args.resume)
            print(f"Batch complete: {result['succeeded']}/{result['total']} succeeded; "
                  f"{result['failed']} failed; {result['skipped']} skipped.")
            if result["manifest"]:
                print(f"Resume manifest: {result['manifest']}")
            for item in result["results"]:
                print(f"[{item['status'].upper()}] {item['source']} -> "
                      f"{item.get('output') or item.get('error') or item.get('reason', '')}")
            return 1 if result["failed"] else 0

        temporary_directory = None
        downloaded = None
        try:
            parsed = urlparse(args.source)
            if parsed.scheme:
                if parsed.scheme.lower() != "https":
                    raise IngestionError("Only HTTPS direct PDF URLs are accepted.")
                temporary_directory = tempfile.TemporaryDirectory(prefix="pageforge-")
                downloaded = download_public_pdf(args.source, Path(temporary_directory.name) / "source.pdf")
                source = downloaded
            else:
                source = Path(args.source)
            if not source.is_file():
                raise IngestionError(f"Input file not found: {source}")
            document = (read_pdf(source, ocr=not getattr(args, "no_ocr", False), language=args.lang)
                        if source.suffix.lower() == ".pdf" else read_image(source, language=args.lang))
            if args.command == "inspect":
                report = assess_document(document)
                print(f"Pages: {report.page_count} | Pages with text: {report.pages_with_text}")
                print(f"Empty pages: {report.empty_pages if report.empty_pages else 'none'}")
                print(f"Low-confidence OCR pages: {report.low_confidence_pages if report.low_confidence_pages else 'none'}")
                for warning in report.warnings:
                    print(f"Warning: {warning}")
                return 0
            output = Path(args.output) if args.output else _default_output(source, args.format)
            EXPORTERS[args.format](document, output)
            print(f"Done: {output.resolve()} | Pages: {len(document.pages)} | Characters: {len(document.text)}")
            return 0
        finally:
            if downloaded is not None:
                downloaded.unlink(missing_ok=True)
            if temporary_directory is not None:
                temporary_directory.cleanup()
    except (IngestionError, PageImportError, VisualSequenceError, HTMLImportError,
            PDFPageRenderError, OSError, ValueError, RuntimeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
