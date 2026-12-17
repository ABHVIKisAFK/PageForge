# Legacy Android overlay

This directory contains the experimental Android floating-overlay companion for the original prototype. It is **not required** for PageForge's general image-to-PDF or OCR workflows.

For general document conversion, use the local web interface or CLI with files you already have permission to process:

- Select local images and export an image-preserving PDF.
- OCR local images or scanned PDFs into DOCX, searchable PDF, TXT or JSON.
- Use numbered filenames to preserve page order when processing a folder.

See the root [README](../README.md) for installation and usage.

## Legacy status

The overlay and its Shizuku bridge are retained as an archived experiment. They are not part of the supported PageForge conversion path. PageForge does not provide workflows for bypassing secure-screen restrictions, DRM, subscriptions or access controls, and should not automate copying from third-party document viewers.

Do not assume the overlay is stable across Android versions, OEM builds, screen sizes or permission changes. The local image/PDF workflows do not depend on it.
