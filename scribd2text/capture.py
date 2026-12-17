"""Shizuku-backed, user-started screen capture for authorised documents.

This uses the Shizuku rish shell bridge. It does not defeat Android secure-screen
protections: protected surfaces may return black frames or fail validation.
"""
from __future__ import annotations

import re
import shutil
import subprocess
import threading
import time
from pathlib import Path
from uuid import uuid4

import fitz
from PIL import Image
from flask import Blueprint, jsonify, render_template_string, request

capture_bp = Blueprint("pageforge_capture", __name__)
OUTPUT_ROOT = Path.home() / "storage" / "downloads" / "PageForge" / "captures"
MAX_FRAMES = 300
MAX_FRAME_BYTES = 40 * 1024 * 1024
RISH_TIMEOUT = 20
_lock = threading.Lock()
_job = {"running": False, "id": None, "count": 0, "error": None, "pdf": None}
_stop = threading.Event()
_worker = None

PAGE = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>PageForge capture</title><style>
body{margin:0;padding:22px;background:#0b1020;color:#edf3ff;font:16px system-ui}
main{max-width:620px;margin:5vh auto;padding:22px;background:#142139;border:1px solid #30435f;border-radius:18px}
label{display:block;margin:16px 0;color:#aab9d0}select,input,button{font:inherit;padding:10px;border-radius:9px}
select{background:#0b1425;color:#edf3ff;border:1px solid #30435f}
button{border:0;background:#a9caff;color:#10182b;font-weight:700;margin:8px 8px 8px 0}
#status{white-space:pre-wrap;color:#aab9d0;margin-top:16px}a{color:#a9caff}
</style></head><body><main><a href="/">← PageForge</a><h1>Screen capture</h1>
<p>Start a capture, switch to a document you are authorised to reproduce, then return here and press Stop. Android may block screenshots of protected content.</p>
<label>Scroll direction <select id="direction"><option value="down">Down</option><option value="up">Up</option><option value="left">Left</option><option value="right">Right</option></select></label>
<label>Delay after each scroll <select id="delay"><option value="1.2">1.2 seconds</option><option value="1.8">1.8 seconds</option><option value="2.5">2.5 seconds</option><option value="3.5">3.5 seconds</option></select></label>
<label><input id="authorised" type="checkbox"> I have permission to capture and reproduce this document.</label>
<button id="start">Start</button><button id="stop">Stop and build PDF</button>
<div id="status">Checking Shizuku bridge…</div></main>
<script>
const status=document.getElementById('status');
async function refresh(){try{const r=await fetch('/capture/status');const j=await r.json();status.textContent=j.error||('Running: '+j.running+'\nCaptured frames: '+j.count+(j.pdf?'\nPDF: '+j.pdf:''));}catch(e){status.textContent='Could not read capture status.'}}
document.getElementById('start').onclick=async()=>{if(!document.getElementById('authorised').checked){status.textContent='Confirm you are authorised to reproduce this document.';return}
const r=await fetch('/capture/start',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({direction:document.getElementById('direction').value,delay:Number(document.getElementById('delay').value)})});const j=await r.json();status.textContent=j.error||'Capture started. Switch to your document, then return here to stop.'};
document.getElementById('stop').onclick=async()=>{const r=await fetch('/capture/stop',{method:'POST'});const j=await r.json();status.textContent=j.error||'Stopping and creating PDF…';setTimeout(refresh,1500)};
setInterval(refresh,2000);refresh();
</script></body></html>"""


def _rish():
    path = shutil.which("rish")
    if not path:
        raise RuntimeError("Shizuku rish was not found in PATH. Install/configure the official rish script and grant its shell access.")
    return path


def _shell(command: str, timeout: int = RISH_TIMEOUT) -> bytes:
    result = subprocess.run([_rish(), "-c", command], capture_output=True, timeout=timeout)
    if result.returncode:
        detail = result.stderr.decode("utf-8", "replace").strip()[-400:]
        raise RuntimeError(detail or "Shizuku shell command failed.")
    return result.stdout


def _screen_size():
    output = _shell("wm size").decode("utf-8", "replace")
    matches = re.findall(r"(\d+)x(\d+)", output)
    if not matches:
        raise RuntimeError("Could not read Android screen dimensions through Shizuku.")
    return tuple(map(int, matches[-1]))


def _validated_png(data: bytes) -> Image.Image:
    if not data or len(data) > MAX_FRAME_BYTES or not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise RuntimeError("Android did not return a valid PNG screenshot. No image was saved.")
    try:
        import io
        with Image.open(io.BytesIO(data)) as probe:
            probe.verify()
        image = Image.open(io.BytesIO(data)).convert("RGB")
        if image.width < 100 or image.height < 100:
            raise ValueError("Screenshot dimensions are unexpectedly small.")
        return image
    except Exception as exc:
        raise RuntimeError("Screenshot data failed PNG integrity validation.") from exc


def _swipe(direction: str, width: int, height: int):
    x, y = width // 2, height // 2
    if direction == "down":
        args = (x, int(height * .78), x, int(height * .28))
    elif direction == "up":
        args = (x, int(height * .28), x, int(height * .78))
    elif direction == "left":
        args = (int(width * .78), y, int(width * .28), y)
    else:
        args = (int(width * .28), y, int(width * .78), y)
    _shell("input swipe " + " ".join(map(str, args)) + " 350")


def _make_pdf(job_dir: Path, count: int, job_id: str) -> str:
    if count < 1:
        raise RuntimeError("No valid screenshots were captured.")
    pdf_path = OUTPUT_ROOT / f"capture-{job_id}.pdf"
    doc = fitz.open()
    try:
        for index in range(1, count + 1):
            image_path = job_dir / f"{index:04d}.png"
            with Image.open(image_path) as image:
                width, height = image.size
            page = doc.new_page(width=width, height=height)
            page.insert_image(page.rect, filename=str(image_path))
        doc.save(pdf_path, garbage=4, deflate=True)
    finally:
        doc.close()
    return str(pdf_path)


def _run_capture(job_id: str, direction: str, delay: float):
    global _job
    job_dir = OUTPUT_ROOT / f"frames-{job_id}"
    count = 0
    try:
        OUTPUT_ROOT.mkdir(parents=True, exist_ok=True)
        job_dir.mkdir(parents=True, exist_ok=False)
        width, height = _screen_size()
        while not _stop.is_set() and count < MAX_FRAMES:
            data = _shell("screencap -p", timeout=RISH_TIMEOUT)
            image = _validated_png(data)
            count += 1
            image.save(job_dir / f"{count:04d}.png", format="PNG", optimize=True)
            with _lock:
                _job["count"] = count
            if _stop.wait(delay):
                break
            _swipe(direction, width, height)
            if _stop.wait(delay):
                break
        pdf = _make_pdf(job_dir, count, job_id)
        with _lock:
            _job.update(running=False, pdf=pdf, error=None)
    except Exception as exc:
        with _lock:
            _job.update(running=False, error=str(exc))
    finally:
        _stop.clear()


@capture_bp.get("/capture")
def capture_page():
    return render_template_string(PAGE)


@capture_bp.get("/capture/status")
def capture_status():
    with _lock:
        return jsonify(_job.copy())


@capture_bp.post("/capture/start")
def capture_start():
    global _worker, _job
    data = request.get_json(silent=True) or {}
    direction = data.get("direction", "down")
    delay = data.get("delay", 1.2)
    if direction not in {"up", "down", "left", "right"} or not isinstance(delay, (int, float)) or not 1 <= delay <= 5:
        return jsonify(error="Invalid capture settings."), 400
    with _lock:
        if _job["running"]:
            return jsonify(error="A capture is already running."), 409
        job_id = uuid4().hex
        _job = {"running": True, "id": job_id, "count": 0, "error": None, "pdf": None}
        _stop.clear()
        _worker = threading.Thread(target=_run_capture, args=(job_id, direction, float(delay)), daemon=True)
        _worker.start()
    return jsonify(started=True, id=job_id)


@capture_bp.post("/capture/stop")
def capture_stop():
    _stop.set()
    return jsonify(stopping=True)


def register_capture(app):
    app.register_blueprint(capture_bp)
