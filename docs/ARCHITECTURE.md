# PageForge architecture

PageForge separates local source ingestion, document processing and output generation.

- `engine/ingestion.py`: reads local PDFs/images, extracts embedded PDF text and invokes OCR for scanned pages.
- `engine/pdf_pages.py`: renders a local PDF one page at a time into ordered PNG or JPEG files, preserving page rotation and refusing to overwrite existing output.
- `engine/visual.py`: validates and OCRs local page-image folders in natural filename order.
- `exporters/original_pdf.py`: creates a visual PDF from supplied images without OCR.
- `exporters/`: writes text-based PDF, DOCX, TXT and JSON.
- `web.py`: loopback-only Flask interface, upload validation and temporary upload lifecycle.
- `cli.py`: PageForge command-line entry points.
- `engine/batch.py`: batch conversion and crash-safe resume manifest.

## Two independent page workflows

### PDF snap-page conversion

The `pdf-to-images` command imports a PDF already available on the device and renders each page directly from the PDF. It does not open or control another app. Rendering is sequential to bound memory use. Output names are zero-padded in page order, PDF page rotation is applied by the renderer, and existing output files are never silently overwritten. PNG is lossless; JPEG quality is configurable.

The generated image folder can be passed to `images-to-pdf` to create a visual PDF again. This round trip is raster-based, so it preserves page appearance at the chosen resolution rather than the original PDF's selectable text or vector objects.

### Automatic viewer capture

Automatic scrolling is a separate Android capture workflow, not a dependency of the local PDF renderer. It is suitable only for a viewer that the user can access and operate normally. The capture controller should treat Android `TYPE_VIEW_SCROLLED` events as evidence that the viewer reported a scroll, not as proof that the document has ended. A missing event must be classified as undetected movement or unsupported viewer behaviour, never as end-of-document. Captured pages should be deduplicated and retained when the user stops a job.

The viewer-capture workflow must not bypass DRM, subscription controls, secure-screen restrictions or other access controls. The local PDF renderer remains usable independently if Android capture is unavailable.

## Keep image preservation separate from OCR

An image-preserving PDF contains original page images and must not depend on Tesseract. A searchable PDF is generated from extracted text and has different fidelity characteristics. Never route image-to-PDF jobs through OCR.

## Ordering

PDF pages are rendered in their source order with zero-padded filenames. Web uploads are prefixed with their selection index. CLI image folders use natural filename ordering, so `page_2.png` precedes `page_10.png`. Exporters preserve the supplied order.

## Temporary files and network

The web interface accepts local files only, binds to `127.0.0.1`, and removes per-job uploads in a `finally` block. The CLI can fetch direct public HTTPS PDFs; URL validation rejects private network addresses, disallows redirects and checks the connected peer IP.

## Tests

Changes to ordering, image handling, upload validation, OCR, exporters or temporary-file lifecycle require regression tests. PDF page conversion tests cover page count/order, rotation-aware dimensions, PNG/JPEG output, invalid options and overwrite protection.
