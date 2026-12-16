"""Optional local-only browser interface. Start with: python -m scribd2text.web"""
from pathlib import Path
from uuid import uuid4
import re
from flask import Flask, request, render_template_string, send_file, abort
from werkzeug.utils import secure_filename
from .engine.ingestion import read_pdf, read_image, IMAGE_SUFFIXES
from .engine.page_import import read_page_export
from .exporters.txt import export_txt
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf
from .exporters.json_export import export_json

ROOT = Path.home() / "Scribd2Text"
UPLOADS = ROOT / "uploads"
OUTPUTS = ROOT / "output"
ALLOWED = IMAGE_SUFFIXES | {".pdf", ".json"}
app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 50 * 1024 * 1024

PAGE = """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Scribd2Text</title><style>
body{font:16px system-ui;max-width:760px;margin:35px auto;padding:0 18px;background:#10131a;color:#edf0f7}
main{background:#1b2230;padding:24px;border-radius:16px}input,select,button{font:inherit;padding:10px;margin:8px 0;max-width:100%}
button{background:#8db7ff;border:0;border-radius:8px;color:#10131a;font-weight:700}
small{color:#b5c0d2}.result{overflow-wrap:anywhere}
</style></head><body><main><h1>Scribd2Text</h1>
<p>Extract text from an authorised PDF/image, or rebuild from an approved page-text JSON export.</p>
<form method="post" enctype="multipart/form-data">
<input type="file" name="document" accept=".pdf,.json,.png,.jpg,.jpeg,.tif,.tiff,.bmp,.webp" required><br>
<label>Export format <select name="format"><option>txt</option><option>docx</option><option>pdf</option><option>json</option></select></label><br>
<label>OCR language <input name="lang" value="eng" maxlength="20"></label><br>
<button type="submit">Extract document</button></form>
{% if message %}<p class="result">{{message}}</p>{% endif %}
{% if download %}<p><a href="/download/{{download}}">Download converted file</a></p>{% endif %}
<small>Runs on this device only. No document is uploaded to a remote server.</small></main></body></html>"""

@app.get("/")
def home():
    return render_template_string(PAGE, message=None, download=None)

@app.post("/")
def extract():
    UPLOADS.mkdir(parents=True, exist_ok=True)
    OUTPUTS.mkdir(parents=True, exist_ok=True)
    upload = request.files.get("document")
    if not upload or not upload.filename:
        return render_template_string(PAGE, message="Choose a file first.", download=None), 400
    safe = secure_filename(upload.filename)
    suffix = Path(safe).suffix.lower()
    if suffix not in ALLOWED:
        return render_template_string(PAGE, message="Unsupported file type.", download=None), 400
    job = uuid4().hex
    source = UPLOADS / f"{job}{suffix}"
    upload.save(source)
    try:
        lang = (request.form.get("lang") or "eng")[:20]
        if suffix == ".json":\n            doc = read_page_export(source)\n        elif suffix == ".pdf":\n            doc = read_pdf(source, language=lang)\n        else:\n            doc = read_image(source, language=lang)\n        fmt = request.form.get("format", "txt").lower()
        exporters = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}
        if fmt not in exporters: abort(400)
        target = OUTPUTS / f"{job}.{fmt}"
        exporters[fmt](doc, target)
        msg = f"Extracted {len(doc.pages)} page(s), {len(doc.text)} characters."
        return render_template_string(PAGE, message=msg, download=target.name)
    except Exception as exc:
        return render_template_string(PAGE, message=f"Could not process file: {exc}", download=None), 400
    finally:
        source.unlink(missing_ok=True)

@app.get("/download/<name>")
def download(name):
    # Only generated files in the dedicated output directory may be served.
    if not re.fullmatch(r"[0-9a-f]{32}\.(txt|docx|pdf|json)", name):
        abort(404)
    target = OUTPUTS / name
    if not target.is_file(): abort(404)
    return send_file(target, as_attachment=True, download_name=target.name)

def main():
    app.run(host="127.0.0.1", port=8765, debug=False)

if __name__ == "__main__":
    main()
