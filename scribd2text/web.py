"""Local-only PageForge interface for user-supplied PDFs and images."""
from pathlib import Path
import re
import shutil
from uuid import uuid4

from flask import Flask, abort, render_template_string, request, send_file
from markupsafe import Markup, escape
from werkzeug.utils import secure_filename

from .engine.ingestion import IMAGE_SUFFIXES, read_image, read_pdf
from .engine.page_import import read_page_export
from .engine.visual import read_image_sequence, VisualSequenceError
from .exporters.docx import export_docx
from .exporters.json_export import export_json
from .exporters.original_pdf import export_original_pdf
from .exporters.pdf import export_pdf
from .exporters.txt import export_txt

DOWNLOADS = Path.home() / "storage" / "downloads"
ROOT = DOWNLOADS / "PageForge" if DOWNLOADS.is_dir() else Path.home() / "PageForge"
UPLOADS, OUTPUTS = ROOT / "uploads", ROOT / "output"
ALLOWED = IMAGE_SUFFIXES | {".pdf", ".json"}
EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 100 * 1024 * 1024

from .viewer import register_viewer
register_viewer(app)

PAGE = r"""<!doctype html><html lang="en"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#0b1020"><title>PageForge · Document studio</title>
<style>
:root{color-scheme:dark;--bg:#0b1020;--line:#293954;--ink:#edf3ff;--muted:#9aabc5;--accent:#9cc4ff;--good:#8de0bb;--bad:#ff9d9d}
*{box-sizing:border-box}body{margin:0;background:radial-gradient(ellipse at 15% 0%,#1b2a49 0,transparent 38%),var(--bg);color:var(--ink);font:15px/1.55 system-ui,sans-serif}
.wrap{width:min(900px,100%);margin:auto;padding:26px 18px 56px}.top{display:flex;align-items:center;gap:12px;margin:12px 0 30px}.mark{width:42px;height:42px;border-radius:13px;background:linear-gradient(135deg,#9cc4ff,#c5a8ff);display:grid;place-items:center;color:#10182b;font-weight:900;font-size:20px}.brand{font-weight:800;font-size:19px}.subbrand{font-size:12px;color:var(--muted)}
.hero{margin-bottom:24px}.eyebrow{color:var(--accent);font-size:11px;font-weight:800;letter-spacing:.16em;text-transform:uppercase}.hero h1{font-size:clamp(30px,6vw,48px);line-height:1.05;letter-spacing:-.05em;margin:9px 0 12px}.hero p{max-width:620px;color:var(--muted);margin:0}
.panel{background:linear-gradient(150deg,#17233a,#0f1829);border:1px solid var(--line);border-radius:22px;padding:clamp(17px,4vw,28px);box-shadow:0 20px 60px #0003}.hint{color:var(--muted);font-size:13px;margin:0 0 17px}
.drop{display:block;border:1.5px dashed #496184;background:#0b1425;border-radius:16px;padding:25px 16px;text-align:center;cursor:pointer}.drop:hover{border-color:var(--accent)}.drop strong{display:block}.drop span{font-size:12px;color:var(--muted)}.drop input{position:absolute;width:1px;height:1px;opacity:0}
.file-list{margin:12px 0 0;padding:0;list-style:none;display:grid;gap:7px}.file-list li{display:flex;justify-content:space-between;gap:12px;background:#0b1425;border:1px solid var(--line);border-radius:10px;padding:9px 11px;font-size:12px}.file-list em{font-style:normal;color:var(--muted)}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:14px}.field{display:block;font-size:13px;font-weight:650;margin:18px 0 7px}.select{width:100%;background:#0b1425;border:1px solid var(--line);border-radius:11px;padding:12px;color:var(--ink);font:inherit}
.actions{display:flex;align-items:center;gap:14px;flex-wrap:wrap;margin-top:23px}.submit{border:0;border-radius:12px;padding:13px 20px;background:linear-gradient(110deg,#9cc4ff,#c4b3ff);color:#10182b;font:inherit;font-weight:800;cursor:pointer}.submit:disabled{opacity:.5}.status{font-size:13px;color:var(--muted)}
.result{margin-top:18px;padding:14px 16px;border-radius:13px;background:#102a27;border:1px solid #28584b;color:var(--good)}.result.error{background:#321c25;border-color:#70404b;color:var(--bad)}.result a{color:inherit;font-weight:800}
.footer{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin-top:16px}.foot-card{border:1px solid var(--line);border-radius:14px;padding:13px;background:#101a2c}.foot-card b{display:block;font-size:12px}.foot-card span{font-size:11px;color:var(--muted)}.note{font-size:12px;color:var(--muted);margin:18px 2px 0}
@media(max-width:560px){.wrap{padding:16px 13px 36px}.grid,.footer{grid-template-columns:1fr}.panel{border-radius:17px}}
</style></head><body><div class="wrap">
<header class="top"><div class="mark">P</div><div><div class="brand">PageForge</div><div class="subbrand">PRIVATE · LOCAL DOCUMENT STUDIO</div></div></header>
<section class="hero"><div class="eyebrow">Local-first · Private · No cloud OCR</div><h1>Turn pages into<br>usable documents.</h1><p>Combine images into faithful PDFs or extract editable text from your own scans, notes and documents. Processing stays on this device.</p></section>
<main class="panel"><h2>Create a document</h2><p class="hint"><a href="/viewer" style="color:var(--accent);font-weight:700">Open the local PDF viewer →</a> · Continuous scroll, optional page snap and gesture controls.</p><p class="hint">Choose one PDF, one image, approved page-text JSON, or multiple page images in the order you want.</p>
<form id="convert-form" method="post" enctype="multipart/form-data">
<label class="drop" id="drop-zone"><input id="files" type="file" name="documents" accept=".pdf,.json,.png,.jpg,.jpeg,.tif,.tiff,.bmp,.webp" multiple><strong>Tap to choose files or drop them here</strong><span>PDF · PNG · JPG · TIFF · BMP · WEBP · JSON</span></label>
<ul class="file-list" id="file-list" aria-live="polite"></ul>
<div class="grid"><div><label class="field" for="format">Output format</label><select class="select" id="format" name="format"><option value="image-pdf">PDF · preserve original images</option><option value="pdf">PDF · searchable text</option><option value="docx">Word document (.docx)</option><option value="txt">Plain text (.txt)</option><option value="json">Structured data (.json)</option></select></div>
<div><label class="field" for="lang">OCR language</label><select class="select" id="lang" name="lang"><option value="eng">English</option><option value="hin">Hindi</option><option value="eng+hin">English + Hindi</option></select></div></div>
<div class="actions"><button class="submit" id="submit" type="submit">Convert document</button><span class="status" id="status">Files are processed locally.</span></div></form>
{% if message %}<div class="result {{ 'error' if error else '' }}" role="status">{{message|safe}}</div>{% endif %}
</main><section class="footer"><div class="foot-card"><b>Image-preserving PDF</b><span>Keep the original page appearance without OCR.</span></div><div class="foot-card"><b>Editable text</b><span>OCR images and scanned PDFs into useful formats.</span></div><div class="foot-card"><b>Local by design</b><span>No remote AI service or public upload endpoint.</span></div></section>
<p class="note">Only process material you own or are authorised to reproduce. Uploads are temporary and removed after processing. Outputs are saved in PageForge.</p></div>
<script>
const input=document.getElementById('files'),list=document.getElementById('file-list'),zone=document.getElementById('drop-zone'),form=document.getElementById('convert-form'),submit=document.getElementById('submit'),status=document.getElementById('status');
function showFiles(files){list.replaceChildren();[...files].forEach((file,i)=>{const li=document.createElement('li'),name=document.createElement('span'),size=document.createElement('em');name.textContent=(i+1)+'. '+file.name;size.textContent=(file.size/1024/1024).toFixed(2)+' MB';li.append(name,size);list.append(li)});status.textContent=files.length?files.length+' file(s) selected.':'Files are processed locally.'}
input.addEventListener('change',()=>showFiles(input.files));zone.addEventListener('dragover',e=>e.preventDefault());zone.addEventListener('drop',e=>{e.preventDefault();if(e.dataTransfer.files.length){input.files=e.dataTransfer.files;showFiles(input.files)}});form.addEventListener('submit',()=>{submit.disabled=true;submit.textContent='Processing…';status.textContent='Keep this tab open while conversion runs.'});
</script></body></html>"""


def _render(message=None, error=False, status=200):
    safe = escape(message) if error and message is not None else Markup(message) if message is not None else None
    return render_template_string(PAGE, message=safe, error=error), status


@app.get("/")
def home():
    return _render()


@app.post("/")
def convert():
    UPLOADS.mkdir(parents=True, exist_ok=True)
    OUTPUTS.mkdir(parents=True, exist_ok=True)
    uploads = [item for item in request.files.getlist("documents") if item and item.filename]
    if not uploads:
        return _render("Choose at least one local file.", True, 400)
    job_id = uuid4().hex
    job_dir = UPLOADS / job_id
    try:
        language = (request.form.get("lang") or "eng").strip()
        fmt = (request.form.get("format") or "docx").lower()
        if language not in {"eng", "hin", "eng+hin"}:
            return _render("Unsupported OCR language selection.", True, 400)
        if fmt not in EXPORTERS and fmt != "image-pdf":
            return _render("Unsupported output format.", True, 400)
        suffixes = [Path(secure_filename(item.filename)).suffix.lower() for item in uploads]
        if any(suffix not in ALLOWED for suffix in suffixes):
            return _render("One or more files have an unsupported type.", True, 400)
        if len(uploads) > 1 and any(suffix not in IMAGE_SUFFIXES for suffix in suffixes):
            return _render("Multi-file jobs must contain image pages only.", True, 400)
        if fmt == "image-pdf" and any(suffix not in IMAGE_SUFFIXES for suffix in suffixes):
            return _render("Image-preserving PDF requires one or more image files.", True, 400)

        job_dir.mkdir(parents=True, exist_ok=True)
        saved = []
        for index, item in enumerate(uploads, 1):
            suffix = suffixes[index - 1]
            safe_name = secure_filename(item.filename) or f"page_{index:04d}{suffix}"
            target = job_dir / (f"{index:04d}_{safe_name}" if len(uploads) > 1 else safe_name)
            item.save(target)
            saved.append(target)

        if fmt == "image-pdf":
            target = OUTPUTS / f"{job_id}.pdf"
            export_original_pdf(saved, target)
            return _render(f'PDF created · {len(saved)} original image page(s) · <a href="/download/{target.name}">Download PDF</a>')

        if len(saved) > 1:
            document = read_image_sequence(job_dir, language=language)
        elif suffixes[0] == ".json":
            document = read_page_export(saved[0])
        elif suffixes[0] == ".pdf":
            document = read_pdf(saved[0], language=language)
        else:
            document = read_image(saved[0], language=language)

        target = OUTPUTS / f"{job_id}.{fmt}"
        EXPORTERS[fmt](document, target)
        return _render(f'Conversion complete · {len(document.pages)} page(s) · {len(document.text)} characters · <a href="/download/{target.name}">Download {fmt.upper()}</a>')
    except (OSError, ValueError, RuntimeError, VisualSequenceError) as exc:
        return _render(f"Could not process these files: {exc}", True, 400)
    finally:
        if job_dir.exists():
            shutil.rmtree(job_dir, ignore_errors=True)


@app.get("/download/<name>")
def download(name):
    if not re.fullmatch(r"[0-9a-f]{32}\.(txt|docx|pdf|json)", name):
        abort(404)
    target = OUTPUTS / name
    if not target.is_file():
        abort(404)
    return send_file(target, as_attachment=True, download_name=target.name)


@app.errorhandler(413)
def too_large(_error):
    return _render("The selected files exceed the 100 MB upload limit.", True, 413)


def main():
    app.run(host="127.0.0.1", port=8765, debug=False)


if __name__ == "__main__":
    main()
