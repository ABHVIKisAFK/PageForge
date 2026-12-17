# PageForge architecture

PageForge separates local source ingestion, document processing and output generation.

- `engine/ingestion.py`: reads local PDFs and images, extracts embedded PDF text and invokes OCR for scanned pages.
- `engine/visual.py`: validates and OCRs local page-image folders in natural filename order.
- `exporters/original_pdf.py`: creates a visual PDF from supplied images without OCR.
- `exporters/`: writes text-based PDF, DOCX, TXT and JSON.
- `web.py`: loopback-only Flask interface, upload validation and temporary upload lifecycle.
- `cli.py`: PageForge command-line entry points.
- `engine/batch.py`: batch conversion and crash-safe resume manifest.

## Keep image preservation separate from OCR

An image-preserving PDF contains original page images and must not depend on Tesseract. A searchable PDF is generated from extracted text and has different fidelity characteristics. Never route image-to-PDF jobs through OCR.

## Ordering

Web uploads are prefixed with their selection index. CLI image folders use natural filename ordering, so `page_2.png` precedes `page_10.png`. Exporters preserve the supplied order.

## Temporary files and network

The web interface accepts local files only, binds to `127.0.0.1`, and removes per-job uploads in a `finally` block. The CLI can fetch direct public HTTPS PDFs; URL validation rejects private network addresses, disallows redirects and checks the connected peer IP.

## Tests

Changes to ordering, image handling, upload validation, OCR, exporters or temporary-file lifecycle require regression tests.
