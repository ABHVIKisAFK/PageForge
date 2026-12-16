from scribd2text.engine.doctor import diagnose


def test_doctor_returns_structured_diagnostics():
    report = diagnose()
    assert "checks" in report
    assert isinstance(report["checks"], list)
    assert report["required_missing"] >= 0
    assert all({"name", "status", "detail", "required"} <= set(item) for item in report["checks"])
