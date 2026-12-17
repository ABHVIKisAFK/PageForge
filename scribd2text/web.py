"""Local-only browser interface for processing user-supplied documents."""
from pathlib import Path
import json
from uuid import uuid4
import re
import shutil
import subprocess
import threading
import tempfile

from flask import Flask, request, render_template_string, send_file, abort, jsonify
from markupsafe import Markup, escape
from werkzeug.utils import secure_filename
from urllib.parse import quote_plus

from .engine.ingestion import (
    read_pdf, read_image, download_public_pdf, IMAGE_SUFFIXES,
)
from .engine.page_import import read_page_export
from .engine.visual import read_image_sequence, VisualSequenceError
from .engine.phone_capture import (capture_viewer, _validate_viewer_url, PhoneCaptureError,
                                   _screen_size, save_button_calibration)
from .exporters.txt import export_txt
from .exporters.docx import export_docx
from .exporters.pdf import export_pdf
from .exporters.original_pdf import export_original_pdf
from .exporters.json_export import export_json

DOWNLOADS = Path.home() / "storage" / "downloads"
ROOT = (DOWNLOADS / "Scribd2Text") if DOWNLOADS.is_dir() else (Path.home() / "Scribd2Text")
UPLOADS = ROOT / "uploads"
OUTPUTS = ROOT / "output"
ALLOWED = IMAGE_SUFFIXES | {".pdf", ".json"}
EXPORTERS = {"txt": export_txt, "docx": export_docx, "pdf": export_pdf, "json": export_json}
_PHONE_JOBS = {}
_PHONE_STOP_EVENTS = {}
_PHONE_LOCK = threading.Lock()

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 100 * 1024 * 1024

PAGE = r"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#0b1020">
<title>Scribd2Text · Local document studio</title>
<style>
:root{color-scheme:dark;--bg:#0b1020;--panel:#111a2d;--panel2:#17233a;--line:#293954;--ink:#edf3ff;--muted:#9aabc5;--accent:#9cc4ff;--accent2:#c5a8ff;--good:#8de0bb;--bad:#ff9d9d}
*{box-sizing:border-box}body{margin:0;background:radial-gradient(ellipse at 15% 0%,#1b2a49 0,transparent 38%),var(--bg);color:var(--ink);font:15px/1.55 system-ui,-apple-system,Segoe UI,sans-serif}
.wrap{width:min(920px,100%);margin:auto;padding:26px 18px 56px}.top{display:flex;align-items:center;gap:12px;margin:12px 0 30px}.mark{width:42px;height:42px;border-radius:13px;background:linear-gradient(135deg,var(--accent),var(--accent2));display:grid;place-items:center;color:#10182b;font-weight:900;font-size:20px}.brand{font-weight:750;letter-spacing:-.03em;font-size:19px}.subbrand{font-size:12px;color:var(--muted)}
.hero{margin-bottom:24px}.eyebrow{color:var(--accent);font-size:11px;font-weight:800;letter-spacing:.16em;text-transform:uppercase}.hero h1{font-size:clamp(30px,6vw,48px);line-height:1.05;letter-spacing:-.055em;margin:9px 0 12px}.hero p{max-width:610px;color:var(--muted);margin:0}
.panel{background:linear-gradient(150deg,rgba(23,35,58,.98),rgba(15,24,41,.98));border:1px solid var(--line);border-radius:22px;padding:clamp(17px,4vw,28px);box-shadow:0 20px 60px #0003}
.section-title{font-size:15px;font-weight:750;margin:0 0 5px}.hint{color:var(--muted);font-size:13px;margin:0 0 17px}
.field{display:block;font-size:13px;font-weight:650;margin:18px 0 7px}.url{width:100%;background:#0b1425;border:1px solid var(--line);border-radius:12px;padding:14px;color:var(--ink);font:inherit;outline:none}.url:focus,.select:focus{border-color:var(--accent);box-shadow:0 0 0 3px #9cc4ff20}
.drop{display:block;border:1.5px dashed #496184;background:#0b1425;border-radius:16px;padding:25px 16px;text-align:center;cursor:pointer;transition:.15s}.drop:hover,.drop.over{border-color:var(--accent);background:#14213a}.drop strong{display:block;margin-bottom:4px}.drop span{font-size:12px;color:var(--muted)}.drop input{position:absolute;width:1px;height:1px;opacity:0}
.file-list{margin:12px 0 0;padding:0;list-style:none;display:grid;gap:7px}.file-list li{display:flex;justify-content:space-between;gap:12px;background:#0b1425;border:1px solid var(--line);border-radius:10px;padding:9px 11px;font-size:12px}.file-list em{font-style:normal;color:var(--muted);white-space:nowrap}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:14px}.select{width:100%;background:#0b1425;border:1px solid var(--line);border-radius:11px;padding:12px;color:var(--ink);font:inherit}
.actions{display:flex;align-items:center;gap:14px;flex-wrap:wrap;margin-top:23px}.submit{border:0;border-radius:12px;padding:13px 20px;background:linear-gradient(110deg,var(--accent),#c4b3ff);color:#10182b;font:inherit;font-weight:800;cursor:pointer}.submit:disabled{opacity:.5;cursor:wait}.status{font-size:13px;color:var(--muted)}.result{margin-top:18px;padding:14px 16px;border-radius:13px;background:#102a27;border:1px solid #28584b;color:var(--good)}.result.error{background:#321c25;border-color:#70404b;color:var(--bad)}.result a{color:inherit;font-weight:800}
.footer{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin-top:16px}.foot-card{border:1px solid var(--line);border-radius:14px;padding:13px;background:#101a2c}.foot-card b{display:block;font-size:12px;margin-bottom:3px}.foot-card span{font-size:11px;color:var(--muted)}
.note{font-size:12px;color:var(--muted);margin:18px 2px 0}
@media(max-width:560px){.wrap{padding:16px 13px 36px}.grid,.footer{grid-template-columns:1fr}.panel{border-radius:17px}.drop{padding:22px 12px}}
</style>
</head>
<body><div class="wrap">
<header class="top"><div class="mark">S</div><div><div class="brand">Scribd2Text</div><div class="subbrand">PRIVATE · LOCAL DOCUMENT STUDIO</div></div></header>
<section class="hero"><div class="eyebrow">No cloud processing · No API key</div><h1>Your documents.<br>Readable and organised.</h1><p>Convert PDFs, scanned pages and approved page-text exports into clean files. Processing stays on this device.</p></section>
<section class="panel" style="margin-bottom:18px">
<h2 class="section-title">Find and capture a Scribd document</h2>
<p class="hint">Search in Scribd's normal interface, choose the exact result yourself, then paste its shared document link below. No private storage or hidden viewer access.</p>
<label class="field" for="phone-query">Document title to search</label>
<input class="url" id="phone-query" type="search" placeholder="e.g. Next Topper DPP" autocomplete="off">
<div class="actions"><button class="submit" id="phone-search" type="button">1 · Search in Scribd</button><span class="status">Scribd search opens separately. Select a result, copy its shared link, and paste it below.</span></div>
<label class="field" for="phone-url">Selected document's shared link</label>
<input class="url" id="phone-url" type="url" placeholder="Paste the Scribd link for the result you selected" autocomplete="url">
<div class="grid">
<div><label class="field" for="phone-output">Automatic outputs</label><div class="hint" id="phone-output">OCR text (.txt) + original-view PDF (.pdf)</div></div>
<div><label class="field" for="phone-lang">OCR language</label><select class="select" id="phone-lang"><option value="eng">English</option><option value="hin">Hindi</option><option value="eng+hin">English + Hindi</option></select></div>
</div>
<div class="actions"><button class="submit" id="phone-prepare" type="button">2 · Open selected document</button><button class="submit" id="phone-start" type="button" disabled>3 · Start auto-capture</button><button class="submit" id="phone-stop" type="button" disabled>Stop</button><span class="status" id="phone-status" aria-live="polite">Requires Shizuku rish and Tesseract on this phone.</span></div>
<p class="note">After opening the selected link, return here and start capture. The viewer will be brought forward, then visible pages are captured locally. Stop is always available while a job is running. Use only material you are authorised to reproduce.</p>
</section>
<main class="panel">
<h2 class="section-title">Start a conversion</h2><p class="hint">Choose one source type. Multiple images are treated as pages and sorted by filename.</p>
<form id="convert-form" method="post" enctype="multipart/form-data">
<label class="field" for="url">Direct PDF link <span style="color:var(--muted);font-weight:400">(optional)</span></label>
<input class="url" id="url" type="url" name="url" placeholder="https://example.com/document.pdf" autocomplete="url">
<div class="field">Or select files from your device</div>
<label class="drop" id="drop-zone"><input id="files" type="file" name="documents" accept=".pdf,.json,.png,.jpg,.jpeg,.tif,.tiff,.bmp,.webp" multiple><strong>Tap to choose files or drop them here</strong><span>PDF · PNG · JPG · TIFF · WEBP · approved JSON export</span></label>
<ul class="file-list" id="file-list" aria-live="polite"></ul>
<div class="grid">
<div><label class="field" for="format">Output format</label><select class="select" id="format" name="format"><option value="docx">Word document (.docx)</option><option value="pdf">PDF (.pdf)</option><option value="txt">Plain text (.txt)</option><option value="json">Structured data (.json)</option></select></div>
<div><label class="field" for="lang">OCR language</label><select class="select" id="lang" name="lang"><option value="eng">English</option><option value="hin">Hindi</option><option value="eng+hin">English + Hindi</option></select></div>
</div>
<div class="actions"><button class="submit" id="submit" type="submit">Convert document</button><span class="status" id="status">Files are processed locally.</span></div>
</form>
{% if message %}<div class="result {{ 'error' if error else '' }}" role="status">{{message|safe}}</div>{% endif %}
</main>
<section class="footer"><div class="foot-card"><b>Page-aware OCR</b><span>Combine ordered image pages and flag duplicate images.</span></div><div class="foot-card"><b>Quality checks</b><span>Keep page order and report text extraction results.</span></div><div class="foot-card"><b>Local by design</b><span>No remote AI service or document upload.</span></div></section>
<p class="note">Only process material you own or are authorised to reproduce. Direct links must point to a downloadable PDF, not a document-viewer page. Your converted files are saved in the Scribd2Text output folder.</p>
</div>
<script>
const input=document.getElementById('files'),list=document.getElementById('file-list'),zone=document.getElementById('drop-zone'),url=document.getElementById('url'),form=document.getElementById('convert-form'),submit=document.getElementById('submit'),status=document.getElementById('status');
function showFiles(files){list.replaceChildren();[...files].forEach((file,i)=>{const li=document.createElement('li'),name=document.createElement('span'),size=document.createElement('em');name.textContent=(i+1)+'. '+file.name;size.textContent=(file.size/1024/1024).toFixed(2)+' MB';li.append(name,size);list.append(li)});status.textContent=files.length?files.length+' file(s) selected.':'Files are processed locally.'}
input.addEventListener('change',()=>{url.value='';showFiles(input.files)});
url.addEventListener('input',()=>{if(url.value.trim()){input.value='';showFiles([])}});
zone.addEventListener('dragover',e=>{e.preventDefault();zone.classList.add('over')});
zone.addEventListener('dragleave',()=>zone.classList.remove('over'));
zone.addEventListener('drop',e=>{e.preventDefault();zone.classList.remove('over');if(e.dataTransfer.files.length){input.files=e.dataTransfer.files;showFiles(input.files);url.value=''}});
form.addEventListener('submit',()=>{submit.disabled=true;submit.textContent='Processing…';status.textContent='Keep this tab open while the local conversion runs.'});

const phoneUrl=document.getElementById('phone-url'),phoneQuery=document.getElementById('phone-query'),searchPhone=document.getElementById('phone-search'),preparePhone=document.getElementById('phone-prepare'),startPhone=document.getElementById('phone-start'),stopPhone=document.getElementById('phone-stop'),phoneStatus=document.getElementById('phone-status');
let phoneReady=false,activePhoneJob=null;
searchPhone.addEventListener('click',async()=>{
  try{
    const query=phoneQuery.value.trim();if(!query)throw new Error('Enter a document title first.');
    searchPhone.disabled=true;phoneStatus.textContent='Opening Scribd search…';
    const response=await fetch('/phone/search',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({query})});
    const data=await response.json();if(!response.ok)throw new Error(data.error||'Could not open Scribd search.');
    phoneStatus.textContent='Search opened. Choose the exact document in Scribd, use its Share option to copy its link, then paste that link below.';
  }catch(error){phoneStatus.textContent=error.message}finally{searchPhone.disabled=false}
});
preparePhone.addEventListener('click',async()=>{
  try{
    preparePhone.disabled=true;
    const response=await fetch('/phone/prepare',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({url:phoneUrl.value.trim()})});
    const data=await response.json();if(!response.ok)throw new Error(data.error||'Could not open the link.');
    phoneReady=true;startPhone.disabled=false;phoneStatus.textContent='Browser opened. Sign in if needed, then return here and press Start auto-capture.';
  }catch(error){phoneStatus.textContent=error.message}finally{preparePhone.disabled=false}
});
startPhone.addEventListener('click',async()=>{
  try{
    startPhone.disabled=true;preparePhone.disabled=true;phoneStatus.textContent='Starting capture. The Scribd tab will come to the foreground.';
    const response=await fetch('/phone/start',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({url:phoneUrl.value.trim(),lang:document.getElementById('phone-lang').value})});
    const data=await response.json();if(!response.ok)throw new Error(data.error||'Could not start capture.');
    activePhoneJob=data.job_id;stopPhone.disabled=false;phoneStatus.textContent='Capturing visible pages… switch back here for progress or Stop.';
    const poll=async()=>{
      const result=await fetch('/phone/status/'+data.job_id);const state=await result.json();
      if(state.status==='complete'){
        phoneStatus.replaceChildren();
        const label=document.createElement('span');label.textContent='Complete · '+state.pages+' text segments · '+state.characters+' characters. ';
        const txtLink=document.createElement('a');txtLink.href=state.download_txt;txtLink.textContent='Download OCR text';
        const separator=document.createTextNode(' · ');
        const pdfLink=document.createElement('a');pdfLink.href=state.download_pdf;pdfLink.textContent='Download original-view PDF';
        phoneStatus.append(label,txtLink,separator,pdfLink);activePhoneJob=null;startPhone.disabled=false;preparePhone.disabled=false;stopPhone.disabled=true;return;
      }
      if(state.status==='error'){phoneStatus.textContent='Capture failed: '+state.error;activePhoneJob=null;startPhone.disabled=false;preparePhone.disabled=false;stopPhone.disabled=true;return}
      phoneStatus.textContent=state.phase==='waiting_for_scribd'?'Paused · switch back to the Scribd app to continue.':'Capturing screen '+(state.screen||0)+' · '+(state.segments||0)+' text segments.';
      setTimeout(poll,2000);
    };
    setTimeout(poll,1500);
  }catch(error){phoneStatus.textContent=error.message;startPhone.disabled=false;preparePhone.disabled=false;stopPhone.disabled=true}
});

stopPhone.addEventListener('click',async()=>{
  if(!activePhoneJob)return;
  stopPhone.disabled=true;phoneStatus.textContent='Stopping capture…';
  try{const response=await fetch('/phone/stop/'+activePhoneJob,{method:'POST'});const data=await response.json();if(!response.ok)throw new Error(data.error||'Stop request failed.');phoneStatus.textContent='Stop requested. Waiting for the current screenshot to finish.';}
  catch(error){phoneStatus.textContent=error.message;stopPhone.disabled=false}
});

</script></body></html>"""


def _render(message=None, error=False, status=200):
    safe_message = escape(message) if error and message is not None else Markup(message) if message is not None else None
    return render_template_string(PAGE, message=safe_message, error=error), status


@app.get("/")
def home():
    return _render()


@app.post("/")
def extract():
    UPLOADS.mkdir(parents=True, exist_ok=True)
    OUTPUTS.mkdir(parents=True, exist_ok=True)
    uploads = request.files.getlist("documents")
    uploads = [item for item in uploads if item and item.filename]
    # Backwards compatibility with the old single-file field.
    legacy = request.files.get("document")
    if legacy and legacy.filename and not uploads:
        uploads = [legacy]
    url = (request.form.get("url") or "").strip()
    if bool(uploads) == bool(url):
        return _render("Choose either one direct PDF link or one or more local files.", True, 400)

    job = uuid4().hex
    source = None
    source_dir = UPLOADS / job
    try:
        lang = (request.form.get("lang") or "eng").strip()
        if lang not in {"eng", "hin", "eng+hin"}:
            return _render("Unsupported OCR language selection.", True, 400)

        if url:
            source = UPLOADS / f"{job}.pdf"
            download_public_pdf(url, source)
            doc = read_pdf(source, language=lang)
        else:
            suffixes = [Path(secure_filename(item.filename)).suffix.lower() for item in uploads]
            if any(suffix not in ALLOWED for suffix in suffixes):
                return _render("One or more files have an unsupported type.", True, 400)
            if len(uploads) > 1:
                if any(suffix not in IMAGE_SUFFIXES for suffix in suffixes):
                    return _render("For a multi-file job, select image pages only.", True, 400)
                source_dir.mkdir(parents=True, exist_ok=True)
                for index, item in enumerate(uploads, 1):
                    original = secure_filename(item.filename) or f"page_{index:04d}.png"
                    # Prefixing the selection order makes the page order deterministic
                    # even when filenames do not contain page numbers.
                    target = source_dir / f"{index:04d}_{original}"
                    item.save(target)
                doc = read_image_sequence(source_dir, language=lang)
            else:
                item = uploads[0]
                suffix = suffixes[0]
                source = UPLOADS / f"{job}{suffix}"
                item.save(source)
                if suffix == ".json":
                    doc = read_page_export(source)
                elif suffix == ".pdf":
                    doc = read_pdf(source, language=lang)
                else:
                    doc = read_image(source, language=lang)

        fmt = (request.form.get("format") or "docx").lower()
        if fmt not in EXPORTERS:
            return _render("Unsupported output format.", True, 400)
        target = OUTPUTS / f"{job}.{fmt}"
        EXPORTERS[fmt](doc, target)
        message = (
            f"Conversion complete · {len(doc.pages)} page(s) · "
            f"{len(doc.text)} characters · <a href=\"/download/{target.name}\">Download {fmt.upper()}</a>"
        )
        return _render(message)
    except (OSError, ValueError, RuntimeError, VisualSequenceError) as exc:
        return _render(f"Could not process this source: {str(exc)}", True, 400)
    finally:
        if source is not None:
            source.unlink(missing_ok=True)
        if source_dir.exists():
            shutil.rmtree(source_dir, ignore_errors=True)



@app.post("/phone/search")
def phone_search():
    data = request.get_json(silent=True) or request.form
    query = (data.get("query") or "").strip()
    if not query or len(query) > 180:
        return jsonify(error="Enter a document title up to 180 characters."), 400
    opener = shutil.which("termux-open-url")
    if not opener:
        return jsonify(error="termux-open-url is missing. Run: pkg install termux-tools"), 400
    search_url = "https://www.scribd.com/search?query=" + quote_plus(query)
    result = subprocess.run([opener, search_url], check=False, capture_output=True, text=True)
    if result.returncode:
        return jsonify(error=result.stderr.strip() or "Android could not open Scribd search."), 400
    return jsonify(status="opened")

@app.post("/phone/prepare")
def phone_prepare():
    data = request.get_json(silent=True) or request.form
    try:
        url = _validate_viewer_url((data.get("url") or "").strip())
        opener = shutil.which("termux-open-url")
        if not opener:
            return jsonify(error="termux-open-url is missing. Run: pkg install termux-tools"), 400
        result = subprocess.run([opener, url], check=False, capture_output=True, text=True)
        if result.returncode:
            return jsonify(error=result.stderr.strip() or "Android could not open the browser URL."), 400
        return jsonify(status="opened")
    except PhoneCaptureError as exc:
        return jsonify(error=str(exc)), 400


def _phone_worker(job_id, url, language):
    job = _PHONE_JOBS[job_id]
    try:
        OUTPUTS.mkdir(parents=True, exist_ok=True)
        txt_target = OUTPUTS / f"{job_id}.txt"
        pdf_target = OUTPUTS / f"{job_id}.pdf"
        with tempfile.TemporaryDirectory(prefix=f"{job_id}-screens-", dir=OUTPUTS) as capture_dir:
            doc = capture_viewer(
                url, language=language, max_screens=250, scroll_wait=1.5,
                confirm_ready=False,
                open_viewer=bool(url),
                progress=lambda screen, segments, phase="capturing": job.update(screen=screen, segments=segments, phase=phase),
                original_pages_dir=capture_dir,
                stop_event=_PHONE_STOP_EVENTS[job_id],
            )
            export_original_pdf(Path(capture_dir).glob("*.png"), pdf_target)
            # OCR the final PDF so TXT is generated from the retained visual file.
            pdf_document = read_pdf(pdf_target, language=language, dpi=180)
            export_txt(pdf_document, txt_target)
        job.update(
            status="complete", pages=len(pdf_document.pages), characters=len(pdf_document.text),
            download_txt=f"/download/{txt_target.name}",
            download_pdf=f"/download/{pdf_target.name}",
            original_pages=doc.metadata.get("original_capture_pages", 0),
            page_check=doc.metadata.get("page_sequence_check", {}),
        )
    except Exception as exc:
        job.update(status="error", error=str(exc))
    finally:
        _PHONE_STOP_EVENTS.pop(job_id, None)
        _PHONE_LOCK.release()


@app.get("/phone/calibration-status")
def phone_calibration_status():
    from .engine.phone_capture import _calibration_path, load_button_calibration
    width, height = _screen_size()
    path = _calibration_path()
    try:
        stored = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    except (OSError, json.JSONDecodeError):
        stored = {}
    has_any = bool(stored.get("profiles")) or any(
        isinstance(value, dict) and "x" in value for value in stored.values()
    )
    return jsonify(width=width, height=height,
                   orientation="landscape" if width > height else "portrait",
                   has_calibration=load_button_calibration(width, height) is not None,
                   has_any_calibration=has_any)


@app.post("/phone/calibrate")
def phone_calibrate():
    data = request.get_json(silent=True) or request.form
    try:
        width, height = _screen_size()
        x, y = int(data.get("x")), int(data.get("y"))
        save_button_calibration(x, y, width, height)
        from .engine.phone_capture import _rish
        _rish(f"input tap {x} {y}", timeout=8)
        return jsonify(status="calibrated", x=x, y=y, width=width, height=height,
                       orientation="landscape" if width > height else "portrait")
    except (TypeError, ValueError, PhoneCaptureError) as exc:
        return jsonify(error=str(exc)), 400


@app.post("/phone/start-current")
def phone_start_current():
    data = request.get_json(silent=True) or request.form
    return _start_phone_job(None, (data.get("lang") or "eng").strip())


def _start_phone_job(url, language):
    if language not in {"eng", "hin", "eng+hin"}:
        return jsonify(error="Unsupported OCR language."), 400
    if not _PHONE_LOCK.acquire(blocking=False):
        return jsonify(error="A phone capture is already running."), 409
    job_id = uuid4().hex
    _PHONE_JOBS[job_id] = {"status": "running", "screen": 0, "segments": 0}
    _PHONE_STOP_EVENTS[job_id] = threading.Event()
    try:
        worker = threading.Thread(target=_phone_worker, args=(job_id, url, language), daemon=True)
        worker.start()
    except Exception:
        _PHONE_LOCK.release()
        _PHONE_JOBS.pop(job_id, None)
        raise
    return jsonify(job_id=job_id, status="running")


@app.post("/phone/start")
def phone_start():
    data = request.get_json(silent=True) or request.form
    try:
        url = _validate_viewer_url((data.get("url") or "").strip())
    except PhoneCaptureError as exc:
        return jsonify(error=str(exc)), 400
    return _start_phone_job(url, (data.get("lang") or "eng").strip())


@app.post("/phone/stop/<job_id>")
def phone_stop(job_id):
    if not re.fullmatch(r"[0-9a-f]{32}", job_id) or job_id not in _PHONE_JOBS:
        abort(404)
    if _PHONE_JOBS[job_id].get("status") != "running":
        return jsonify(error="This capture is no longer running."), 409
    event = _PHONE_STOP_EVENTS.get(job_id)
    if event is None:
        return jsonify(error="Stop control is unavailable for this job."), 409
    event.set()
    return jsonify(status="stop_requested")

@app.get("/phone/status/<job_id>")
def phone_status(job_id):
    if not re.fullmatch(r"[0-9a-f]{32}", job_id) or job_id not in _PHONE_JOBS:
        abort(404)
    return jsonify(_PHONE_JOBS[job_id])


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
