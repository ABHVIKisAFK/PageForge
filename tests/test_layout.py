from scribd2text.engine.layout import clean_text

def test_normalizes_line_endings_and_blank_lines():
    assert clean_text("one\r\n\r\ntwo\n\n\nthree") == "one\n\ntwo\n\nthree"

def test_joins_hyphenated_line_break():
    assert clean_text("docu-\nment") == "document"

def test_strips_outer_whitespace():
    assert clean_text("  hello  \n") == "hello"
