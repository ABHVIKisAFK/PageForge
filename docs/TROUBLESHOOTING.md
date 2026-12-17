# PageForge troubleshooting

## The PDF looks right but has no selectable text

You likely chose **PDF · preserve original images**. This output keeps each image as a page and does not run OCR. Choose **PDF · searchable text**, DOCX or TXT when you need extracted text.

## Image sequence order is wrong

- In the web interface, select images in the intended page order.
- For CLI folders, use numbered names such as `page_001.png`, `page_002.png`.
- Natural sorting places `page_2.png` before `page_10.png`.

## OCR output is blank or incomplete

- Check that the image is readable and not mostly blank.
- Confirm Tesseract is installed.
- Check language packs with `tesseract --list-langs`.
- Select the correct OCR language.

## Web interface does not open

1. Confirm `pageforge-web` is running.
2. Open `http://127.0.0.1:8765` on the same device.
3. Check whether another process is using port 8765.

## A file is rejected

The web interface accepts PDF, PNG, JPG/JPEG, TIFF, BMP, WebP and page-text JSON. Multi-file jobs must contain images only. The upload size limit is 100 MB.

## Android capture is not available

The old viewer-capture experiment is not part of PageForge. Use local images or PDFs you are authorised to process. PageForge does not bypass secure-screen protections or access controls.
