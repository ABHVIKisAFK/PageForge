from pathlib import Path

from PIL import Image

from scribd2text import interactive
from scribd2text.cli import main


def test_find_files_matches_local_image_name(tmp_path):
    image = tmp_path / "holiday_scan.png"
    Image.new("RGB", (20, 20), "white").save(image)
    assert interactive.find_files("holiday", roots=[tmp_path]) == [image.resolve()]


def test_find_files_ignores_symlinked_files(tmp_path):
    target = tmp_path / "actual.png"
    Image.new("RGB", (20, 20), "white").save(target)
    root = tmp_path / "search"
    root.mkdir()
    link = root / "shortcut.png"
    try:
        link.symlink_to(target)
    except OSError:
        import pytest
        pytest.skip("Symlinks unavailable")
    assert interactive.find_files("shortcut", roots=[root]) == []


def test_pageforge_without_arguments_launches_terminal_search(monkeypatch):
    called = []
    monkeypatch.setattr(interactive, "run_search", lambda: called.append(True) or 0)
    assert main([]) == 0
    assert called == [True]


def test_search_results_use_natural_filename_order(tmp_path):
    for name in ("page_10.png", "page_2.png", "scan.png"):
        Image.new("RGB", (10, 10), "white").save(tmp_path / name)
    results = interactive.find_files(".png", roots=[tmp_path])
    assert [path.name for path in results] == ["page_2.png", "page_10.png", "scan.png"]
