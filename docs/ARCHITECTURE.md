# Architecture

PageForge separates source ingestion, document processing and output generation.

## Main layers

- `scribd2text/engine/ingestion.py`: reads local PDFs and single images; extracts embedded PDF text and invokes OCR for scanned pages.
- `scribd2text/engine/visual.py`: reads a local directory of page images, validates the sequence, applies natural filename ordering and OCRs each page.
- `scribd2text/exporters/original_pdf.py`: creates a visual PDF from supplied images without OCR.
- `scribd2text/exporters/`: writes text-based PDF, DOCX, TXT and JSON.
- `scribd2text/web.py`: local Flask interface and temporary upload lifecycle.
- `scribd2text/cli.py`: command-line entry points.
- `android-overlay/`: legacy experimental Android companion, optional and outside the supported image/PDF path.

## Keep image preservation separate from OCR

An image-preserving PDF is a container for the original page images. It should not depend on Tesseract or an OCR result. A searchable PDF is generated from extracted text and has different fidelity characteristics.

Do not route image-to-PDF jobs through OCR. This keeps the operation fast, avoids unnecessary dependencies, and prevents OCR errors from changing the visual source.

## Ordering

- Web multi-file uploads preserve the order in which the user selected files by prefixing a sequence number.
- CLI image folders use natural filename ordering, so `page_2.png` precedes `page_10.png`.
- Exporters must preserve the supplied sequence and should not apply ordinary lexicographic sorting to numbered page names.

## Temporary files

Web uploads are stored under a per-job directory and removed in a `finally` block. Generated output files are kept in the output directory. Do not expose the Flask development server on a public interface; the application binds to loopback.

## Regression expectations

Changes to ordering, image handling, PDF export, upload validation or job lifecycle should include tests. The test workflow compiles the package and runs pytest on the main branch and active revamp branches.
