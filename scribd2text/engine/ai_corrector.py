"""Explicitly opt-in AI-assisted OCR cleanup via an OpenAI-compatible endpoint.

No provider is contacted unless the caller enables correction and supplies an API key.
Document text is sent to that provider; use only with content you are permitted to share.
"""
import json
import os
from urllib.error import HTTPError, URLError
from urllib.parse import urlparse
from urllib.request import Request, urlopen

class AICorrectionError(RuntimeError):
    pass

def correct_text(text: str, *, timeout: int = 45) -> str:
    api_key = os.getenv("SCRIBD2TEXT_AI_API_KEY")
    model = os.getenv("SCRIBD2TEXT_AI_MODEL")
    base_url = os.getenv("SCRIBD2TEXT_AI_BASE_URL", "https://api.groq.com/openai/v1").rstrip("/")
    if not api_key or not model:
        raise AICorrectionError(
            "AI correction is opt-in. Set SCRIBD2TEXT_AI_API_KEY and SCRIBD2TEXT_AI_MODEL."
        )
    parsed = urlparse(base_url)
    if parsed.scheme != "https" and parsed.hostname not in {"localhost", "127.0.0.1"}:
        raise AICorrectionError("AI endpoint must use HTTPS (or localhost for a local model).")
    if not text.strip():
        return text
    if len(text) > 12000:
        raise AICorrectionError("Page text exceeds the 12,000-character AI correction limit.")
    payload = {
        "model": model,
        "temperature": 0,
        "messages": [
            {"role": "system", "content": (
                "You are a conservative OCR proofreader. Correct only clear OCR mistakes. "
                "Preserve every fact, number, name, equation, order, paragraph and language. "
                "Never summarise, rewrite, infer missing text, or add information. "
                "If a passage is uncertain, leave it unchanged. Return only the corrected text."
            )},
            {"role": "user", "content": text},
        ],
    }
    request = Request(
        base_url + "/chat/completions",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urlopen(request, timeout=timeout) as response:
            result = json.loads(response.read().decode("utf-8"))
        corrected = result["choices"][0]["message"]["content"]
    except (HTTPError, URLError, TimeoutError, KeyError, IndexError, ValueError) as exc:
        raise AICorrectionError(f"AI correction request failed: {exc}") from exc
    if not isinstance(corrected, str) or not corrected.strip():
        raise AICorrectionError("AI provider returned an empty correction.")
    return corrected.strip()

def correct_document(doc):
    """Correct pages independently and retain originals if a page fails."""
    from copy import deepcopy
    result = deepcopy(doc)
    for page in result.pages:
        if not page.text.strip():
            continue
        original = page.text
        try:
            page.text = correct_text(original)
            page.warnings.append("AI-assisted proofreading applied; compare with the source.")
        except AICorrectionError as exc:
            page.warnings.append(f"AI correction skipped: {exc}")
    return result
