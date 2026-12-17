from types import SimpleNamespace

import pytest
from PIL import Image

from scribd2text.engine import phone_capture as phone



def test_capture_png_uses_shared_storage_file_instead_of_rish_binary_stream(tmp_path, monkeypatch):
    storage = tmp_path / "storage" / "pictures"
    storage.mkdir(parents=True)
    monkeypatch.setattr(phone.Path, "home", lambda: tmp_path)
    png_path = tmp_path / "screen.png"
    commands = []

    def fake_rish(command, timeout=20, expect_png=False):
        commands.append(command)
        filename = command.rsplit("/", 1)[-1]
        Image.new("RGB", (24, 32), (12, 34, 56)).save(storage / filename, format="PNG")
        return b""

    monkeypatch.setattr(phone, "_rish", fake_rish)
    phone._capture_png(png_path)

    with Image.open(png_path) as image:
        assert image.size == (24, 32)
    assert len(commands) == 1
    assert commands[0].startswith("screencap -p /sdcard/Pictures/")
    assert list(storage.iterdir()) == []


def test_capture_png_rejects_invalid_shared_storage_image(tmp_path, monkeypatch):
    storage = tmp_path / "storage" / "pictures"
    storage.mkdir(parents=True)
    monkeypatch.setattr(phone.Path, "home", lambda: tmp_path)

    def fake_rish(command, timeout=20, expect_png=False):
        filename = command.rsplit("/", 1)[-1]
        (storage / filename).write_bytes(b"not a valid png")

    monkeypatch.setattr(phone, "_rish", fake_rish)
    with pytest.raises(phone.PhoneCaptureError, match="invalid screenshot file"):
        phone._capture_png(tmp_path / "screen.png")
    assert list(storage.iterdir()) == []


def test_validate_only_https_scribd_urls():
    assert phone._validate_viewer_url("https://www.scribd.com/document/123/example").startswith("https://")
    for url in (
        "http://www.scribd.com/document/123/example",
        "https://example.com/document/123",
        "file:///etc/passwd",
        "https://user:pass@scribd.com/document/123",
    ):
        with pytest.raises(phone.PhoneCaptureError):
            phone._validate_viewer_url(url)


def test_page_label_detection():
    assert phone._page_label("Page 12 of 40") == "12/40"
    assert phone._page_label("12 / 40") == "12/40"
    assert phone._page_label("No page counter here") is None


def test_overlap_lines_removed_between_scroll_captures():
    merged = phone._remove_overlap(
        "Heading\nThis is the first line\nThis is the shared line",
        "This is the shared line\nThis is the next line",
    )
    assert merged == "This is the next line"


def test_capture_viewer_scrolls_ocr_and_stops_at_bottom(tmp_path, monkeypatch):
    import builtins

    monkeypatch.setattr(phone, "_screen_size", lambda: (1080, 2400))
    monkeypatch.setattr(phone, "_is_scribd_foreground", lambda: True)
    monkeypatch.setattr(phone.shutil, "which", lambda name: "/usr/bin/termux-open-url")
    monkeypatch.setattr(
        phone.subprocess, "run",
        lambda *args, **kwargs: SimpleNamespace(returncode=0, stderr="", stdout=""),
    )
    monkeypatch.setattr(builtins, "input", lambda prompt: "")
    monkeypatch.setattr(phone.time, "sleep", lambda seconds: None)

    signatures = [b"A", b"B", b"C", b"C", b"C", b"C"]
    signature_index = {"value": 0}

    def fake_signature(path):
        value = signatures[signature_index["value"]]
        signature_index["value"] += 1
        return value

    monkeypatch.setattr(phone, "_signature", fake_signature)
    capture_index = {"value": 0}

    def fake_capture(path):
        capture_index["value"] += 1
        signature = signatures[capture_index["value"] - 1]
        pixel = {b"A": 1, b"B": 2, b"C": 3}[signature]
        Image.new("RGB", (32, 32), (pixel, 0, 0)).save(path)

    monkeypatch.setattr(phone, "_capture_png", fake_capture)
    monkeypatch.setattr(phone, "_wait_for_render_stable", lambda path: None)
    texts = iter([
        ("Page 1 of 3\nHeading\nShared line", 0.9),
        ("Shared line\nMiddle content", 0.8),
        ("Page 3 of 3\nFinal content", 0.85),
    ])
    monkeypatch.setattr(phone, "image_to_text", lambda image, language: next(texts))
    swipe_commands = []
    monkeypatch.setattr(phone, "_rish", lambda command, timeout=20: swipe_commands.append(command) or b"")

    doc = phone.capture_viewer(
        "https://www.scribd.com/document/123/example",
        max_screens=20,
        confirm_ready=True,
        button_position=(900, 2200),
    )

    assert len(doc.pages) == 3
    assert doc.pages[1].text == "Middle content"
    assert doc.metadata["viewer_page_labels"] == []
    assert doc.metadata["page_sequence_check"]["status"] == "not_used_fullscreen_mode"
    assert len(swipe_commands) == 6
    assert all(command == "input tap 900 2200" for command in swipe_commands)
    assert doc.metadata["end_detection"] == "three consecutive unchanged full-screen captures"
    assert doc.metadata["capture_mode"] == "fullscreen_only"


def test_rejects_invalid_capture_limits():
    with pytest.raises(phone.PhoneCaptureError):
        phone.capture_viewer("https://www.scribd.com/document/1/test", max_screens=0)


def test_capture_preserves_unique_screen_images_for_original_view(tmp_path, monkeypatch):
    import builtins

    monkeypatch.setattr(phone, "_screen_size", lambda: (1080, 2400))
    monkeypatch.setattr(phone, "_is_scribd_foreground", lambda: True)
    monkeypatch.setattr(phone.shutil, "which", lambda name: "/usr/bin/termux-open-url")
    monkeypatch.setattr(
        phone.subprocess, "run",
        lambda *args, **kwargs: SimpleNamespace(returncode=0, stderr="", stdout=""),
    )
    monkeypatch.setattr(builtins, "input", lambda prompt: "")
    monkeypatch.setattr(phone.time, "sleep", lambda seconds: None)
    signatures = [b"A", b"B", b"B", b"B", b"B"]
    signature_counter = {"value": 0}
    capture_counter = {"value": 0}

    def fake_signature(path):
        value = signatures[signature_counter["value"]]
        signature_counter["value"] += 1
        return value

    def fake_capture(path):
        value = signatures[capture_counter["value"]]
        capture_counter["value"] += 1
        Image.new("RGB", (32, 48), (ord(value), 0, 0)).save(path)

    monkeypatch.setattr(phone, "_signature", fake_signature)
    monkeypatch.setattr(phone, "_capture_png", fake_capture)
    monkeypatch.setattr(phone, "_wait_for_render_stable", lambda path: None)
    monkeypatch.setattr(phone, "image_to_text", lambda image, language: ("Recognised text", 0.9))
    monkeypatch.setattr(phone, "_rish", lambda command, timeout=20: b"")

    original_dir = tmp_path / "original-pages"
    doc = phone.capture_viewer(
        "https://www.scribd.com/document/123/example",
        max_screens=10, confirm_ready=True, original_pages_dir=original_dir,
        button_position=(900, 2200),
    )
    saved = sorted(original_dir.glob("*.png"))
    assert len(saved) == 2
    assert doc.metadata["original_capture_pages"] == 2


def test_wait_for_render_stable_accepts_only_repeated_matching_frames(tmp_path, monkeypatch):
    frames = iter([b"loading", b"rendered", b"rendered", b"rendered"])
    def fake_capture(path):
        from PIL import Image
        frame = next(frames)
        colour = 20 if frame == b"loading" else 80
        Image.new("RGB", (20, 20), (colour, colour, colour)).save(path)
    signatures = iter([b"loading", b"rendered", b"rendered", b"rendered"])
    monkeypatch.setattr(phone, "_capture_png", fake_capture)
    monkeypatch.setattr(phone, "_signature", lambda path: next(signatures))
    monkeypatch.setattr(phone.time, "sleep", lambda seconds: None)
    target = tmp_path / "screen.png"
    phone._wait_for_render_stable(target, timeout=2, interval=0)
    assert target.is_file()
    assert not target.with_name("screen_render_probe.png").exists()


def test_button_calibration_is_scoped_to_exact_resolution_and_orientation(tmp_path, monkeypatch):
    monkeypatch.setattr(phone, "_calibration_path", lambda: tmp_path / "button_calibration.json")
    phone.save_button_calibration(900, 2100, 1080, 2400)
    assert phone.load_button_calibration(1080, 2400) == (900, 2100)
    assert phone.load_button_calibration(2400, 1080) is None
    assert phone.load_button_calibration(720, 1600) is None


def test_button_calibration_rejects_out_of_bounds_coordinates(tmp_path, monkeypatch):
    monkeypatch.setattr(phone, "_calibration_path", lambda: tmp_path / "button_calibration.json")
    with pytest.raises(phone.PhoneCaptureError, match="outside the current screen"):
        phone.save_button_calibration(1080, 2400, 1080, 2400)
