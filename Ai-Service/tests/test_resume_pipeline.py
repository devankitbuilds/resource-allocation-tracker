from app.services.resume_pipeline import prepare_resume_embeddings


def test_prepare_resume_embeddings():

    resume_text = """
    John is a Python developer with 3 years of experience.

    Skills:
    Python, FastAPI, PostgreSQL, Docker, REST APIs.

    Projects:
    Developed REST APIs using FastAPI and PostgreSQL.
    """

    results = prepare_resume_embeddings(resume_text)

    assert len(results) > 0

    for result in results:
        assert "chunk_index" in result
        assert "text" in result
        assert "embedding" in result

        assert len(result["embedding"]) == 768
        assert len(result["text"]) > 0