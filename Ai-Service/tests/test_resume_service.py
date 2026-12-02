from app.services.resume_service import (
    clean_resume_text,
    split_resume_text,
    prepare_resume_chunks
)


def test_clean_resume_text():
    text = "Python   Developer\r\n\r\n\r\nFastAPI"

    cleaned = clean_resume_text(text)

    assert cleaned == "Python Developer\n\nFastAPI"


def test_split_resume_text():
    text = "Python developer. " * 200

    chunks = split_resume_text(text)

    assert len(chunks) > 1
    assert all(len(chunk) <= 1000 for chunk in chunks)


def test_split_empty_text():
    chunks = split_resume_text("   ")

    assert chunks == []

def test_chunk_overlap():
    text = "a" * 2500

    chunks = split_resume_text(text)

    assert len(chunks) > 1
    assert chunks[0][-150:] == chunks[1][:150]



def test_prepare_resume_chunks():
    text = "Java developer\r\n\r\n\r\nExperienced in React and SQL."

    chunks = prepare_resume_chunks(text)

    assert len(chunks) > 0
    assert all(chunk.strip() for chunk in chunks)
    assert "\r\n" not in chunks[0]