"""Shared document data structures."""
from dataclasses import asdict, dataclass, field
from typing import Any

@dataclass
class Page:
    number: int
    text: str
    source: str
    confidence: float | None = None
    warnings: list[str] = field(default_factory=list)

@dataclass
class Document:
    title: str
    source: str
    pages: list[Page]
    metadata: dict[str, Any] = field(default_factory=dict)

    @property
    def text(self) -> str:
        return "\n\n".join(p.text.strip() for p in self.pages if p.text.strip())

    def to_dict(self) -> dict[str, Any]:
        return {"title": self.title, "source": self.source, "metadata": self.metadata,
                "pages": [asdict(p) for p in self.pages], "page_count": len(self.pages),
                "character_count": len(self.text)}
