# PageForge troubleshooting

## Termux cannot find your files

Run `termux-setup-storage`, approve the Android permission prompt, close and reopen Termux, then run `pageforge` again. Search checks the current folder, shared storage and Downloads.

## The terminal search screen does not start

Run `cd ~/PageForge` and then `pageforge`. If you cloned the project to another directory, change to that directory instead.

## OCR output is blank or incomplete

Run `pageforge doctor`. Make sure Tesseract is installed and the selected language data is available. Use `tesseract --list-langs` to see installed languages.

## The PDF has no selectable text

Image-preserving PDF mode embeds the original images and does not run OCR. Choose searchable PDF, DOCX or TXT to extract text.

## The optional web interface does not start

Install the optional dependency with `python -m pip install '.[web]'`, then run `pageforge-web`. The web interface is optional; the built-in terminal search screen does not need it.

## A Termux package cannot be found

Run `termux-change-repo`, select a working mirror, then retry `bash install_termux.sh`.

## Android capture is not available

PageForge processes local images and PDFs you are authorised to use. It does not bypass secure-screen restrictions, DRM, subscriptions or other access controls.
