# Troubleshooting

## The PDF looks right but has no selectable text

You likely chose **PDF · preserve original images**. That output keeps each image as a page image and does not run OCR. Choose **PDF · searchable text**, DOCX or TXT when you need extracted text.

## Image sequence order is wrong

- In the web interface, select images in the intended page order.
- For a CLI folder, use numbered names such as `page_001.png`, `page_002.png`.
- Avoid ambiguous names such as `a.png`, `b.png` if their intended order is not obvious.

## OCR output is blank or incomplete

- Check that the image is readable and not mostly blank.
- Confirm that Tesseract is installed.
- Confirm that the selected language pack is installed with `tesseract --list-langs`.
- Try the correct OCR language. English and Hindi are supported by the current interface.

## Web interface does not open

1. Confirm the server is running in Termux or the desktop terminal.
2. Open `http://127.0.0.1:8765` on the same device.
3. Check that another process is not already using port 8765.

## A file is rejected

The web interface accepts PDF, PNG, JPG/JPEG, TIFF, BMP, WebP and approved page-text JSON. Multi-file jobs must contain images only. The upload size limit is 100 MB.

## Android overlay issues

The Android overlay is a legacy experimental component and is not needed for image-to-PDF or OCR. Use the local-file workflow instead. The application does not attempt to bypass Android secure-screen restrictions or other access controls.
