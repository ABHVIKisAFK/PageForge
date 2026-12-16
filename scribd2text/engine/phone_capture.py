"""Capture visible, user-authorised document pages from an Android browser.

Uses Shizuku's rish shell only for ordinary Android screen capture and touch
input. It does not inspect app storage, call viewer APIs, or defeat secure
screen-capture restrictions.
"""
from __future__ import annotations

import hashlib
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
        match = re.search(r"\\b(?:u\\d+\\s+)?([A-Za-z0-9_.]+)/", line)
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
    url: str,
    language: str = "eng",
    max_screens: int = 250,
    scroll_wait: float = 1.0,
    confirm_ready: bool = True,
    progress=None,
    original_pages_dir: str | Path | None = None,
    stop_event=None,
) -> Document:
    """Open a Scribd URL, wait for user readiness, then OCR while scrolling."""
    url = _validate_viewer_url(url)
    if not 1 <= max_screens <= 1000:
        raise PhoneCaptureError("max_screens must be between 1 and 1000.")
    if not 0.5 <= scroll_wait <= 8:
        raise PhoneCaptureError("scroll_wait must be between 0.5 and 8 seconds.")
    width, height = _screen_size()

    opener = shutil.which("termux-open-url")
    if not opener:
        raise PhoneCaptureError("termux-open-url is missing. Install Termux:API/termux-tools and retry.")
    opened = subprocess.run([opener, url], check=False, capture_output=True, text=True)
    if opened.returncode:
        raise PhoneCaptureError(opened.stderr.strip() or "Android could not open the browser URL.")

    if confirm_ready:
        input(
            "\nThe Scribd link is open. In your browser, sign in if needed and make sure you can "
            "view the first page you are permitted to reproduce.\n"
            "Return to Termux and press ENTER. Scribd2Text will bring the same link back to the "
            "foreground and start capture. Press Ctrl+C to stop early.\n"
        )
        # The normal URL opener reuses the browser session and brings the viewer
        # to the foreground after the user returns to Termux.
        opened = subprocess.run([opener, url], check=False, capture_output=True, text=True)
        if opened.returncode:
            raise PhoneCaptureError(opened.stderr.strip() or "Could not return the browser to the foreground.")

    # Give Android a brief moment to hand the URL to the Scribd app. The loop
    # below waits for Scribd to become foreground before taking any screenshot.
    time.sleep(0.5)

    pages: list[Page] = []
    records = []
    original_pages = Path(original_pages_dir) if original_pages_dir is not None else None
    if original_pages is not None:
        original_pages.mkdir(parents=True, exist_ok=True)
    previous_signature = None
    previous_text = ""
    stable_count = 0
    seen_image_hashes: set[str] = set()

    stopped_by_user = False
    stop_reason = "max_screens"
    screens_seen = 0
    try:
        with tempfile.TemporaryDirectory(prefix="scribd2text-phone-") as temp:
            root = Path(temp)
            for index in range(1, max_screens + 1):
                if stop_event is not None and stop_event.is_set():
                    stopped_by_user = True
                    stop_reason = "stopped_by_user"
                    break
                if not _is_scribd_foreground():
                    if progress:
                        progress(screens_seen, len(pages), "waiting_for_scribd")
                    time.sleep(0.5)
                    continue
                image_path = root / f"screen_{index:04d}.png"
                _capture_png(image_path)
                # If the user switched apps during the screenshot, discard it.
                if not _is_scribd_foreground():
                    image_path.unlink(missing_ok=True)
                    continue
                screens_seen = index
                signature = _signature(image_path)
                if previous_signature is not None and signature == previous_signature:
                    stable_count += 1
                else:
                    stable_count = 0
                if stable_count >= 2:
                    stop_reason = "end_of_document"
                    break

                digest = hashlib.sha256(image_path.read_bytes()).hexdigest()
                if digest not in seen_image_hashes:
                    seen_image_hashes.add(digest)
                    if original_pages is not None:
                        shutil.copy2(image_path, original_pages / f"screen_{index:04d}.png")
                    with Image.open(image_path) as image:
                        text, confidence = image_to_text(image.convert("RGB"), language)
                    text = clean_text(text)
                    page_label = _page_label(text)
                    unique_text = _remove_overlap(previous_text, text) if previous_text else text
                    if unique_text:
                        page_number = len(pages) + 1
                        source = f"android_screen_ocr:{page_label}" if page_label else "android_screen_ocr"
                        pages.append(Page(page_number, unique_text, source, confidence))
                        records.append({
                            "screen": index,
                            "viewer_page": page_label,
                            "characters": len(unique_text),
                            "confidence": confidence,
                        })
                        previous_text = text

                if progress:
                    progress(index, len(pages), "capturing")
                previous_signature = signature
                # Scribd's app turns document pages with a horizontal
                # right-to-left gesture, not a vertical scroll.
                _rish(
                    f"input swipe {int(width * 0.82)} {height // 2} "
                    f"{int(width * 0.18)} {height // 2} 320"
                )
                # Let the page-turn animation settle before the next capture.
                deadline = time.monotonic() + scroll_wait
                while time.monotonic() < deadline:
                    if stop_event is not None and stop_event.is_set():
                        stopped_by_user = True
                        stop_reason = "stopped_by_user"
                        break
                    time.sleep(min(0.2, deadline - time.monotonic()))
                if stopped_by_user:
                    break
    except KeyboardInterrupt:
        stopped_by_user = True
        stop_reason = "stopped_by_user"

    if not pages:
        raise PhoneCaptureError(
            "No readable text was captured. Check that the first document page is visible, "
            "Tesseract is installed, and the selected OCR language is available."
        )

    labels = []
    for record in records:
        label = record["viewer_page"]
        if label and (not labels or labels[-1] != label):
            labels.append(label)
    page_numbers = [int(label.split("/")[0]) for label in labels]
    missing_pages = []
    if len(page_numbers) > 1:
        missing_pages = [
            number for number in range(page_numbers[0], page_numbers[-1] + 1)
            if number not in page_numbers
        ]

    return Document(
        title="Scribd document",
        source=url,
        pages=pages,
        metadata={
            "extraction": "user_authorised_android_visible_screen_ocr",
            "screen_count": screens_seen,
            "captured_segments": len(pages),
            "original_capture_pages": len(list(original_pages.glob("*.png"))) if original_pages else 0,
            "viewer_page_labels": labels,
            "page_sequence_check": {
                "status": "checked" if labels else "page numbers not detected",
                "missing_labels": missing_pages,
                "duplicates": sorted({number for number in page_numbers if page_numbers.count(number) > 1}),
            },
            "capture_log": records,
            "stopped_by_user": stopped_by_user,
            "stop_reason": stop_reason,
            "end_detection": "two consecutive unchanged screen captures",
            "note": "Screen segments are OCR captures, not guaranteed one-to-one original PDF pages.",
        },
    )
