"""Local PDF viewer with continuous scrolling and configurable gestures."""
from __future__ import annotations

from io import BytesIO
from pathlib import Path
from uuid import uuid4

import fitz
from flask import Blueprint, abort, redirect, render_template_string, request, send_file, url_for
from werkzeug.utils import secure_filename

viewer_bp = Blueprint("pageforge_viewer", __name__)
SESSION_ROOT = Path.home() / "PageForge" / "viewer_sessions"
MAX_PDF_BYTES = 100 * 1024 * 1024
MAX_PAGES = 500

UPLOAD_PAGE = """<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>PageForge PDF viewer</title>
<style>
body{margin:0;background:#0b1020;color:#edf3ff;font:16px system-ui;padding:24px}
main{max-width:620px;margin:8vh auto;background:#142139;border:1px solid #30435f;border-radius:20px;padding:24px}
input,button{font:inherit}button{padding:11px 17px;border:0;border-radius:10px;background:#a9caff;color:#10182b;font-weight:700}
p{color:#aab9d0}a{color:#a9caff}
</style><main><a href="/">← PageForge</a><h1>Local PDF viewer</h1>
<p>Choose a PDF stored on your device. It is rendered locally by PageForge.</p>
<form method="post" enctype="multipart/form-data"><input type="file" name="pdf" accept=".pdf,application/pdf" required>
<p><button type="submit">Open PDF</button></p></form></main></html>"""

VIEWER_PAGE = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<meta name="theme-color" content="#0b1020"><title>PageForge · PDF viewer</title>
<style>
:root{color-scheme:dark;--bg:#0b1020;--panel:#142139;--line:#30435f;--ink:#edf3ff;--muted:#aab9d0;--accent:#a9caff}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:14px/1.4 system-ui,sans-serif}
.toolbar{position:sticky;top:0;z-index:5;background:#101a2cF2;border-bottom:1px solid var(--line);padding:10px;display:flex;gap:9px;align-items:center;flex-wrap:wrap}
.toolbar a{color:var(--accent)}label{display:flex;align-items:center;gap:5px;color:var(--muted)}
select,input,button{background:#1b2b45;color:var(--ink);border:1px solid var(--line);border-radius:8px;padding:7px}
button{cursor:pointer}.readout{color:var(--muted);margin-left:auto}
#viewport{height:calc(100dvh - 65px);overflow:auto;overscroll-behavior:contain;scroll-behavior:smooth}
#pages{display:flex;flex-direction:column;align-items:center;gap:12px;padding:12px}
#pages.horizontal{flex-direction:row;align-items:flex-start;width:max-content;min-width:100%;min-height:100%;gap:14px}
.page{display:block;max-width:min(100%,1100px);height:auto;background:white;box-shadow:0 5px 22px #0008}
.horizontal .page{height:calc(100dvh - 100px);width:auto;max-width:none}
.snap #pages{scroll-snap-type:y mandatory}.snap.horizontal #pages{scroll-snap-type:x mandatory}
.snap .page{scroll-snap-align:start}
#pages img{content-visibility:auto}
@media(max-width:600px){.toolbar{gap:6px;padding:8px}.toolbar label{font-size:12px}#viewport{height:calc(100dvh - 105px)}}
</style></head><body>
<nav class="toolbar"><a href="/">PageForge</a>
<label>Layout <select id="layout"><option value="vertical">Vertical</option><option value="horizontal">Horizontal</option></select></label>
<label><input id="snap" type="checkbox"> Page snap</label>
<label><input id="reverseX" type="checkbox"> Reverse left/right</label>
<label><input id="reverseY" type="checkbox"> Reverse up/down</label>
<label>Speed <input id="speed" type="range" min="1" max="5" value="2"></label>
<button id="prev" type="button">← Previous</button><button id="next" type="button">Next →</button>
<span class="readout" id="readout">Page 1 / {{count}}</span></nav>
<div id="viewport"><div id="pages"></div></div>
<script>
(() => {
 const token={{token|tojson}}, count={{count}}, viewport=document.getElementById('viewport');
 const pages=document.getElementById('pages'), layout=document.getElementById('layout');
 const snap=document.getElementById('snap'), reverseX=document.getElementById('reverseX');
 const reverseY=document.getElementById('reverseY'), speed=document.getElementById('speed');
 const readout=document.getElementById('readout');
 let current=1, touch=null;
 function setLayout(){pages.classList.toggle('horizontal',layout.value==='horizontal');viewport.scrollTop=0;viewport.scrollLeft=0}
 layout.addEventListener('change',setLayout);
 snap.addEventListener('change',()=>viewport.classList.toggle('snap',snap.checked));
 function axis(){return layout.value==='horizontal'?'x':'y'}
 function scrollByPage(direction){const a=axis(),amount=(a==='x'?viewport.clientWidth:viewport.clientHeight)*direction;
 viewport.scrollBy({[a==='x'?'left':'top']:amount,behavior:'smooth'})}
 document.getElementById('prev').addEventListener('click',()=>scrollByPage(-1));
 document.getElementById('next').addEventListener('click',()=>scrollByPage(1));
 viewport.addEventListener('wheel',e=>{
   const a=axis(),raw=a==='x'?(e.deltaX||e.deltaY):e.deltaY;
   if(Math.abs(raw)<1)return;
   e.preventDefault();
   const reverse=a==='x'?reverseX.checked:reverseY.checked;
   const factor=Number(speed.value)*0.7*(reverse?-1:1);
   viewport.scrollBy({[a==='x'?'left':'top']:raw*factor,behavior:'auto'});
 },{passive:false});
 viewport.addEventListener('touchstart',e=>{if(e.touches.length===1)touch={x:e.touches[0].clientX,y:e.touches[0].clientY}},{passive:true});
 viewport.addEventListener('touchend',e=>{
   if(!touch||!e.changedTouches.length)return;
   const dx=e.changedTouches[0].clientX-touch.x,dy=e.changedTouches[0].clientY-touch.y;
   touch=null;const a=axis(),delta=a==='x'?dx:dy;
   if(Math.abs(delta)<18)return;
   const reverse=a==='x'?reverseX.checked:reverseY.checked;
   const direction=(delta>0?1:-1)*(reverse?-1:1);
   viewport.scrollBy({[a==='x'?'left':'top']:-direction*Math.abs(delta)*Number(speed.value)*0.8,behavior:'smooth'});
 },{passive:true});
 const observer=new IntersectionObserver(entries=>{
   for(const entry of entries)if(entry.isIntersecting){current=Number(entry.target.dataset.page);readout.textContent='Page '+current+' / '+count}
 },{root:viewport,threshold:0.55});
 for(let n=1;n<=count;n++){
   const img=document.createElement('img');img.className='page';img.dataset.page=n;img.alt='PDF page '+n;
   img.loading=n<=2?'eager':'lazy';img.src='/viewer/'+token+'/page/'+n;
   pages.append(img);observer.observe(img);
 }
})();
</script></body></html>"""


def register_viewer(app):
    app.register_blueprint(viewer_bp)


@viewer_bp.get("/viewer")
def upload_form():
    return UPLOAD_PAGE


@viewer_bp.post("/viewer")
def upload_pdf():
    item = request.files.get("pdf")
    if not item or not item.filename or Path(item.filename).suffix.lower() != ".pdf":
        abort(400, "Choose a PDF file.")
    SESSION_ROOT.mkdir(parents=True, exist_ok=True)
    token = uuid4().hex
    target = SESSION_ROOT / (token + ".pdf")
    item.save(target)
    if target.stat().st_size > MAX_PDF_BYTES:
        target.unlink(missing_ok=True)
        abort(413, "PDF exceeds the 100 MB limit.")
    try:
        with fitz.open(target) as doc:
            if not doc.is_pdf or len(doc) < 1 or len(doc) > MAX_PAGES:
                raise ValueError("PDF must contain between 1 and 500 pages.")
            count = len(doc)
    except (fitz.FileDataError, ValueError):
        target.unlink(missing_ok=True)
        abort(400, "The selected file is not a valid supported PDF.")
    return redirect(url_for("pageforge_viewer.view_pdf", token=token, count=count))


@viewer_bp.get("/viewer/<token>")
def view_pdf(token):
    if len(token) != 32 or any(c not in "0123456789abcdef" for c in token):
        abort(404)
    target = SESSION_ROOT / (token + ".pdf")
    if not target.is_file():
        abort(404)
    try:
        with fitz.open(target) as doc:
            count = len(doc)
    except (fitz.FileDataError, OSError):
        abort(404)
    return render_template_string(VIEWER_PAGE, token=token, count=count)


@viewer_bp.get("/viewer/<token>/page/<int:number>")
def render_page(token, number):
    if len(token) != 32 or any(c not in "0123456789abcdef" for c in token):
        abort(404)
    target = SESSION_ROOT / (token + ".pdf")
    if not target.is_file():
        abort(404)
    try:
        with fitz.open(target) as doc:
            if number < 1 or number > len(doc):
                abort(404)
            pix = doc[number - 1].get_pixmap(matrix=fitz.Matrix(1.5, 1.5), alpha=False)
            data = pix.tobytes("png")
    except (fitz.FileDataError, OSError):
        abort(404)
    return send_file(BytesIO(data), mimetype="image/png", download_name=f"page-{number}.png")
