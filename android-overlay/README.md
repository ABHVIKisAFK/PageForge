# Legacy Android overlay

This directory contains the experimental Android floating-overlay companion for the original Scribd2Text prototype. It is **not required** for PageForge's general image-to-PDF or OCR workflows.

## Supported PageForge workflows

For general document conversion, use the local web interface or CLI with files you already have permission to process:

- Select one or more local images and export an image-preserving PDF.
- OCR local images or scanned PDFs into DOCX, searchable PDF, TXT or JSON.
- Use numbered filenames to preserve page order when processing a folder.

See the root [README](../README.md) for installation and usage.

## Legacy status

The overlay and its Shizuku bridge are retained for compatibility while the project is being refactored. They are experimental and are not part of the supported general-purpose conversion path. This project does not provide workflows for bypassing secure-screen restrictions, DRM, subscriptions, or access controls, and should not be used to automate copying from third-party document viewers.

Do not assume the overlay is stable across Android versions, OEM builds, screen sizes, or permission changes. The local image/PDF workflows do not depend on it.
