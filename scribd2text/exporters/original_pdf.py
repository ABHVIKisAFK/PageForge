"""Export captured screen images as a visual, page-preserving PDF."""
from pathlib import Path
from PIL import Image


def export_original_pdf(image_paths, path: str | Path) -> Path:
    """Create a PDF containing each unique captured screen as a full-page image."""
    paths = sorted((Path(item) for item in image_paths), key=lambda item: item.name)
    if not paths:
        raise ValueError("No captured page images are available for the original-view PDF.")
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    pages = []
    try:
        for source in paths:
            with Image.open(source) as image:
                pages.append(image.convert("RGB").copy())
        first, *remaining = pages
        first.save(
            target,
            "PDF",
            save_all=True,
            append_images=remaining,
            resolution=150.0,
        )
    finally:
        for page in pages:
            page.close()
    return target
