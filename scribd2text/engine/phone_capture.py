"""Capture visible, user-authorised document pages from an Android browser.

Uses Shizuku's rish shell only for ordinary Android screen capture and touch
input. It does not inspect app storage, call viewer APIs, or defeat secure
screen-capture restrictions.
"""
from __future__ import annotations

import hashlib
import json
import re
import shutil
import subprocess
import tempfile
import time
from pathlib import Path
from urllib.parse import urlparse

from PIL import Image

from ..models import Document, Page
from .layout import clean_text
from .ocr import image_to_text

DEFAULT_OUTPUT = Path.home() / "storage" / "downloads" / "Scribd2Text"


class PhoneCaptureError(RuntimeError):
    """Raised when Android capture prerequisites or viewer flow fail."""


def _validate_viewer_url(url: str) -> str:
    parsed = urlparse(url.strip())
    host = (parsed.hostname or "").lower().rstrip(".")
    if parsed.scheme != "https" or not (host == "scribd.com" or host.endswith(".scribd.com")):
        raise PhoneCaptureError("Enter a normal HTTPS Scribd document URL.")
    if parsed.username or parsed.password:
        raise PhoneCaptureError("URLs containing embedded credentials are not accepted.")
    return url.strip()


def _rish(command: str, timeout: int = 20, expect_png: bool = False) -> bytes:
    if not shutil.which("rish"):
        raise PhoneCaptureError(
            "Shizuku shell command 'rish' was not found. In Shizuku, enable terminal-app support, "
            "copy its rish script to $PREFIX/bin/rish, make it executable, then run 'rish -c id'."
        )
    try:
        result = subprocess.run(
            ["rish", "-c", command],
            check=False,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            timeout=timeout,
        )
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise PhoneCaptureError(f"Could not run the Shizuku command: {exc}") from exc
    if result.returncode:
        detail = result.stderr.decode("utf-8", "replace").strip()
        raise PhoneCaptureError(f"Shizuku command failed: {detail or command}")
    if expect_png:
        # Some Shizuku/rish builds forward screencap's binary output on stderr
        # rather than stdout. Locate the PNG signature in either stream.
        png_signature = b"\x89PNG\r\n\x1a\n"
        for stream in (result.stdout, result.stderr):
            offset = stream.find(png_signature)
            if offset >= 0:
                return stream[offset:]
        raise PhoneCaptureError(
            "Shizuku did not return PNG screenshot data on stdout or stderr "
            f"(stdout: {len(result.stdout)} bytes, stderr: {len(result.stderr)} bytes)."
        )
    # rish builds can route command text to stderr. Keep both streams so
    # commands such as `wm size` remain detectable across Shizuku versions.
    return result.stdout + (b"\n" if result.stdout and result.stderr else b"") + result.stderr


def _screen_size() -> tuple[int, int]:
    raw = _rish("wm size").decode("utf-8", "replace")
    matches = re.findall(r"(\d{3,5})x(\d{3,5})", raw)
    if not matches:
        raise PhoneCaptureError(f"Could not determine Android screen size: {raw.strip()}")
    width, height = map(int, matches[-1])
    return width, height


def _calibration_path() -> Path:
    return Path.home() / ".config" / "scribd2text" / "button_calibration.json"


def _orientation(width: int, height: int) -> str:
    return "landscape" if width > height else "portrait"


def save_button_calibration(x: int, y: int, width: int, height: int) -> Path:
    """Save a calibrated next-page button position for one exact display profile."""
    if width < 1 or height < 1 or not (0 <= x < width and 0 <= y < height):
        raise PhoneCaptureError("Calibration coordinates are outside the current screen.")
    path = _calibration_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    try:
        data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    except (OSError, json.JSONDecodeError):
        data = {}
    if "profiles" not in data or not isinstance(data.get("profiles"), dict):
        data = {"profiles": {key: value for key, value in data.items() if isinstance(value, dict)}}
    key = f"{width}x{height}:{_orientation(width, height)}"
    data["profiles"][key] = {"x": int(x), "y": int(y), "width": width, "height": height,
                             "orientation": _orientation(width, height)}
    # Only the most recently calibrated display profile is active. Any later
    # orientation/resolution transition requires a fresh calibration.
    data["active_profile"] = key
    path.write_text(json.dumps(data, indent=2), encoding="utf-8")
    return path


def load_button_calibration(width: int, height: int) -> tuple[int, int] | None:
    """Return coordinates only for the exact resolution and orientation calibrated."""
    path = _calibration_path()
    if not path.is_file():
        return None
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return None
    key = f"{width}x{height}:{_orientation(width, height)}"
    if data.get("active_profile") != key:
        return None
    item = (data.get("profiles") or {}).get(key)
    if not isinstance(item, dict):
        return None
    x, y = item.get("x"), item.get("y")
    if not isinstance(x, int) or not isinstance(y, int) or not (0 <= x < width and 0 <= y < height):
        return None
    return x, y


def _capture_png(destination: Path) -> None:
    """Capture to shared storage, then read the PNG locally.

    Some rish/Shizuku builds corrupt binary stdout even when screencap exits
    successfully. A file target avoids transporting PNG bytes through rish.
    """
    pictures = Path.home() / "storage" / "pictures"
    if not pictures.is_dir():
        raise PhoneCaptureError(
            "Termux shared Pictures storage is unavailable. Run 'termux-setup-storage' "
            "and make sure ~/storage/pictures exists."
        )

    name = f"scribd2text_capture_{time.time_ns()}.png"
    shared_file = pictures / name
    android_file = f"/sdcard/Pictures/{name}"
    try:
        _rish(f"screencap -p {android_file}", timeout=30)
        if not shared_file.is_file():
            raise PhoneCaptureError(
                "Android saved no screenshot in shared Pictures storage. "
                "Check Shizuku permission and shared-storage access."
            )
        data = shared_file.read_bytes()
        try:
            with Image.open(shared_file) as image:
                image.verify()
        except Exception as exc:
            raise PhoneCaptureError(
                "Android created an invalid screenshot file. If the browser blanks "
                "screenshots, Scribd may be applying secure-screen protection; "
                "this tool will not bypass it."
            ) from exc
        destination.write_bytes(data)
    finally:
        shared_file.unlink(missing_ok=True)


def _foreground_package() -> str:
    """Return the resumed Android app package, if Android reports one."""
    raw = _rish("dumpsys activity activities", timeout=15).decode("utf-8", "replace")
    for line in raw.splitlines():
        if "topResumedActivity" not in line and "mResumedActivity" not in line:
            continue
        match = re.search(r"\b(?:u\d+\s+)?([A-Za-z0-9_.]+)/", line)
        if match:
            return match.group(1)
    return ""


def _is_scribd_foreground() -> bool:
    """Only capture while the Scribd app itself is the foreground activity."""
    return "scribd" in _foreground_package().casefold()


def _signature(path: Path) -> bytes:
    with Image.open(path) as source:
        image = source.convert("L")
        width, height = image.size
        # Ignore the status and navigation bars, where the clock/icons change.
        image = image.crop((0, int(height * 0.05), width, int(height * 0.94)))
        image.thumbnail((48, 80), Image.Resampling.LANCZOS)
        image = image.resize((48, 80), Image.Resampling.BILINEAR)
        return image.tobytes()


def _page_signature_changed(previous: bytes, current: bytes, threshold: float = 0.035) -> bool:
    """Ignore tiny UI/render noise while detecting a meaningful page transition."""
    if len(previous) != len(current):
        return True
    if len(previous) < 32:
        return previous != current
    if not previous:
        return False
    changed = sum(abs(a - b) > 12 for a, b in zip(previous, current))
    return changed / len(previous) >= threshold


def _wait_for_render_stable(path: Path, timeout: float = 12.0, interval: float = 0.35) -> None:
    """Replace path with a fresh screenshot after the visible screen settles.

    Two consecutive matching screen signatures are required. If the viewer
    keeps changing until timeout, fail rather than silently OCR a partial render.
    """
    probe = path.with_name(path.stem + "_render_probe.png")
    deadline = time.monotonic() + timeout
    previous = None
    stable = 0
    try:
        while time.monotonic() < deadline:
            _capture_png(probe)
            current = _signature(probe)
            if current == previous:
                stable += 1
            else:
                stable = 0
            if stable >= 2:
                probe.replace(path)
                return
            previous = current
            time.sleep(interval)
    finally:
        probe.unlink(missing_ok=True)
    raise PhoneCaptureError(
        "The document view did not finish rendering within 12 seconds. "
        "Wait for the page to settle and retry."
    )


def _page_label(text: str) -> str | None:
    patterns = (
        r"^\s*page\s*(\d{1,4})\s*(?:of|/)\s*(\d{1,4})\s*$",
        r"^\s*(\d{1,4})\s*/\s*(\d{1,4})\s*$",
    )
    for pattern in patterns:
        match = re.search(pattern, text, re.IGNORECASE | re.MULTILINE)
        if match:
            return f"{match.group(1)}/{match.group(2)}"
    return None


def _line_key(line: str) -> str:
    return re.sub(r"\W+", "", line.casefold())


def _remove_overlap(previous: str, current: str) -> str:
    """Remove repeated OCR lines where consecutive scroll views overlap."""
    if _line_key(previous.strip()) == _line_key(current.strip()):
        return ""
    old_lines = [line.strip() for line in previous.splitlines() if line.strip()]
    new_lines = [line.strip() for line in current.splitlines() if line.strip()]
    old_keys = [_line_key(line) for line in old_lines]
    new_keys = [_line_key(line) for line in new_lines]
    limit = min(len(old_keys), len(new_keys), 40)
    overlap = 0
    for size in range(limit, 0, -1):
        if old_keys[-size:] == new_keys[:size]:
            overlap = size
            break
    return "\n".join(new_lines[overlap:]).strip() if overlap else current.strip()


def capture_viewer(
    url: str | None = None,
    language: str = "eng",
    max_screens: int = 250,
    scroll_wait: float = 1.5,
    confirm_ready: bool = True,
    progress=None,
    original_pages_dir: str | Path | None = None,
    stop_event=None,
    button_position: tuple[int, int] | None = None,
    open_viewer: bool = True,
) -> Document:
    """Capture full-screen visible pages on a fixed 1.5-second tap/capture cycle.

    Page labels are ignored. Capture, compare, save and tap happen in the timed
    loop. OCR is deliberately deferred until capture finishes so OCR cannot
    stretch the page-turn cycle.
    """
    if open_viewer:
        url = _validate_viewer_url(url or "")
    if not 1 <= max_screens <= 1000:
        raise PhoneCaptureError("max_screens must be between 1 and 1000.")
    if not 0.5 <= scroll_wait <= 8:
        raise PhoneCaptureError("The capture cycle must be between 0.5 and 8 seconds.")
    width, height = _screen_size()
    # Scribd's full-screen book viewer advances with a leftward swipe.
    # Derive coordinates from the live display size; no button calibration is needed.
    swipe_start_x = int(width * 0.82)
    swipe_end_x = int(width * 0.18)
    swipe_y = int(height * 0.52)

    if open_viewer:
        opener = shutil.which("termux-open-url")
        if not opener:
            raise PhoneCaptureError("termux-open-url is missing. Install Termux:API/termux-tools and retry.")
        opened = subprocess.run([opener, url], check=False, capture_output=True, text=True)
        if opened.returncode:
            raise PhoneCaptureError(opened.stderr.strip() or "Android could not open the browser URL.")
        if confirm_ready:
            input(
                "\\nThe Scribd document is open. Put it in full-screen mode and show the first page "
                "you are authorised to reproduce.\\nReturn to Termux and press ENTER to start.\\n"
            )
            opened = subprocess.run([opener, url], check=False, capture_output=True, text=True)
            if opened.returncode:
                raise PhoneCaptureError(opened.stderr.strip() or "Could not return the viewer to the foreground.")

    time.sleep(0.3)
    original_pages = Path(original_pages_dir) if original_pages_dir is not None else None
    if original_pages is not None:
        original_pages.mkdir(parents=True, exist_ok=True)
    stopped_by_user = False
    stop_reason = "max_screens"
    screens_seen = 0
    unchanged_cycles = 0
    cycle_overruns = 0
    capture_records: list[dict] = []

    try:
        with tempfile.TemporaryDirectory(prefix="scribd2text-phone-") as temp:
            root = Path(temp)
            previous_signature = None
            unique_images: list[Path] = []
            for index in range(1, max_screens + 1):
                if stop_event is not None and stop_event.is_set():
                    stopped_by_user, stop_reason = True, "stopped_by_user"
                    break
                if not _is_scribd_foreground():
                    if progress:
                        progress(screens_seen, len(unique_images), "waiting_for_scribd")
                    time.sleep(0.2)
                    continue

                cycle_started = time.monotonic()
                current_width, current_height = _screen_size()
                if (current_width, current_height) != (width, height):
                    width, height = current_width, current_height
                    swipe_start_x = int(width * 0.82)
                    swipe_end_x = int(width * 0.18)
                    swipe_y = int(height * 0.52)
                image_path = root / f"screen_{index:04d}.png"
                _capture_png(image_path)
                if not _is_scribd_foreground():
                    image_path.unlink(missing_ok=True)
                    continue
                screens_seen = index
                signature = _signature(image_path)
                changed = previous_signature is None or _page_signature_changed(previous_signature, signature)
                if changed:
                    unchanged_cycles = 0
                    digest = hashlib.sha256(image_path.read_bytes()).hexdigest()
                    if not any(item["digest"] == digest for item in capture_records):
                        saved = root / f"page_{len(unique_images) + 1:04d}.png"
                        shutil.copy2(image_path, saved)
                        unique_images.append(saved)
                        if original_pages is not None:
                            shutil.copy2(saved, original_pages / saved.name)
                        capture_records.append({"screen": index, "digest": digest})
                else:
                    unchanged_cycles += 1

                if progress:
                    progress(index, len(unique_images), "capturing")
                previous_signature = signature
                if stop_event is not None and stop_event.is_set():
                    stopped_by_user, stop_reason = True, "stopped_by_user"
                    break
                _rish(f"input swipe {swipe_start_x} {swipe_y} {swipe_end_x} {swipe_y} 320", timeout=8)

                elapsed = time.monotonic() - cycle_started
                if elapsed > scroll_wait:
                    cycle_overruns += 1
                else:
                    deadline = cycle_started + scroll_wait
                    while time.monotonic() < deadline:
                        if stop_event is not None and stop_event.is_set():
                            stopped_by_user, stop_reason = True, "stopped_by_user"
                            break
                        time.sleep(min(0.05, max(0.0, deadline - time.monotonic())))
                if stopped_by_user:
                    break
                if unchanged_cycles >= 3:
                    stop_reason = "end_of_document_or_no_page_change"
                    break

            # OCR happens after screen capture so it cannot delay the 1.5 s loop.
            pages: list[Page] = []
            records: list[dict] = []
            previous_text = ""
            for saved in unique_images:
                # Stop ends further screen capture, not OCR of pages already saved.
                # Otherwise a quick Stop can discard every captured page.
                with Image.open(saved) as image:
                    text, confidence = image_to_text(image.convert("RGB"), language)
                text = clean_text(text)
                unique_text = _remove_overlap(previous_text, text) if previous_text else text
                if unique_text:
                    pages.append(Page(len(pages) + 1, unique_text, "android_fullscreen_screen_ocr", confidence))
                    records.append({"screen_file": saved.name, "characters": len(unique_text), "confidence": confidence})
                    previous_text = text

    except KeyboardInterrupt:
        stopped_by_user, stop_reason = True, "stopped_by_user"
        pages = []
        records = []

    if not pages:
        raise PhoneCaptureError(
            "No readable full-screen page was captured. Check that the document is visible, "
            "the display is not protected from screenshots, and Tesseract is installed."
        )

    return Document(
        title="Scribd document",
        source=url or "visible_scribd_viewer",
        pages=pages,
        metadata={
            "extraction": "user_authorised_android_visible_screen_ocr",
            "capture_mode": "fullscreen_only",
            "cycle_seconds": scroll_wait,
            "cycle_overruns": cycle_overruns,
            "screen_count": screens_seen,
            "captured_segments": len(pages),
            "original_capture_pages": len(list(original_pages.glob("*.png"))) if original_pages else 0,
            "viewer_page_labels": [],
            "page_sequence_check": {"status": "not_used_fullscreen_mode", "missing_labels": [], "duplicates": []},
            "capture_log": records,
            "page_turn_gesture": {"type": "swipe_left", "start_x": swipe_start_x,
                                  "end_x": swipe_end_x, "y": swipe_y,
                                  "width": width, "height": height},
            "stopped_by_user": stopped_by_user,
            "stop_reason": stop_reason,
            "end_detection": "three consecutive unchanged full-screen captures",
            "note": "Full-screen visible screen captures; viewer page numbers are not used.",
        },
    )
