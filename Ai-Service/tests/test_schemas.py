from app.models.schemas import (
    ChatRequest,
    ChatResponse,
    EmbeddingRequest,
    EmbeddingResponse
)


def test_chat_request():
    request = ChatRequest(
        message="What is resource allocation?"
    )

    assert request.message == "What is resource allocation?"


def test_chat_response():
    response = ChatResponse(
        answer="Resource allocation means assigning resources.",
        model="mistral:7b-instruct-q4_K_M"
    )

    assert response.answer != ""
    assert response.model != ""


def test_embedding_request():
    request = EmbeddingRequest(
        text="Python developer with FastAPI experience"
    )

    assert request.text != ""


def test_embedding_response():
    response = EmbeddingResponse(
        embedding=[0.12, -0.34, 0.56],
        dimensions=3
    )

    assert len(response.embedding) == response.dimensions


from pydantic import ValidationError

from app.models.schemas import (
    ResumeIngestionRequest,
    ResumeIngestionResponse
)


def test_resume_ingestion_request():
    request = ResumeIngestionRequest(
        document_id=12,
        resource_id=45,
        employee_id="EMP1024",
        run_id="run-001",
        resume_text="Experienced Java developer",
        skills=["Java", "React"]
    )

    assert request.document_id == 12
    assert request.resource_id == 45
    assert request.employee_id == "EMP1024"
    assert request.run_id == "run-001"
    assert request.skills == ["Java", "React"]


def test_resume_ingestion_request_rejects_invalid_ids():
    try:
        ResumeIngestionRequest(
            document_id=0,
            resource_id=45,
            employee_id="EMP1024",
            run_id="run-001",
            resume_text="Java developer",
            skills=["Java"]
        )
        assert False, "Expected validation error"
    except ValidationError:
        assert True


def test_resume_ingestion_request_default_skills():
    request = ResumeIngestionRequest(
        document_id=12,
        resource_id=45,
        employee_id="EMP1024",
        run_id="run-001",
        resume_text="Java developer"
    )

    assert request.skills == []
    assert request.run_id == "run-001"


def test_resume_ingestion_response():
    response = ResumeIngestionResponse(
        document_id=12,
        run_id="run-001",
        chunks_indexed=8
    )

    assert response.document_id == 12
    assert response.run_id == "run-001"
    assert response.chunks_indexed == 8


def test_resume_ingestion_request_rejects_empty_run_id():
    try:
        ResumeIngestionRequest(
            document_id=12,
            resource_id=45,
            employee_id="EMP1024",
            run_id="",
            resume_text="Java developer"
        )
        assert False, "Expected validation error"
    except ValidationError:
        assert True