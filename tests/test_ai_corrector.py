import pytest
from scribd2text.engine.ai_corrector import correct_text, AICorrectionError

def test_ai_correction_requires_explicit_credentials(monkeypatch):
    monkeypatch.delenv("SCRIBD2TEXT_AI_API_KEY", raising=False)
    monkeypatch.delenv("SCRIBD2TEXT_AI_MODEL", raising=False)
    with pytest.raises(AICorrectionError, match="opt-in"):
        correct_text("A short sample.")
