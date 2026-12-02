
from fastapi.testclient import TestClient

from app.main import app
import app.api.embeddings as embeddings_api


client = TestClient(app)


def test_create_embedding(monkeypatch):

    def mock_generate_embedding(text):
        return [0.1, 0.2, 0.3]

    monkeypatch.setattr(
        embeddings_api,
        "generate_embedding",
        mock_generate_embedding
    )

    response = client.post(
        "/api/v1/embeddings",
        json={"text": "Python developer"}
    )

    assert response.status_code == 200
    assert response.json() == {
        "embedding": [0.1, 0.2, 0.3],
        "dimensions": 3
    }


def test_create_resume_embeddings(monkeypatch):

    def mock_ingest_resume(
        document_id,
        resource_id,
        employee_id,
        run_id,
        resume_text
    ):
        return 4

    monkeypatch.setattr(
        embeddings_api,
        "ingest_resume",
        mock_ingest_resume
    )

    response = client.post(
        "/api/v1/embeddings/resumes",
        json={
            "document_id": 101,
            "resource_id": 201,
            "employee_id": "EMP001",
            "run_id": "run-001",
            "resume_text": "Python developer with 2 years of experience",
            "skills": ["Python", "FastAPI"]
        }
    )

    assert response.status_code == 200
    assert response.json() == {
        "document_id": 101,
        "run_id": "run-001",
        "chunks_indexed": 4
    }


def test_resume_embeddings_rejects_invalid_request():

    response = client.post(
        "/api/v1/embeddings/resumes",
        json={
            "document_id": -1,
            "resource_id": 201,
            "employee_id": "EMP001",
            "run_id": "run-001",
            "resume_text": "Python developer",
            "skills": []
        }
    )

    assert response.status_code == 422



def test_delete_resume_all_runs(monkeypatch):

    calls = []

    def mock_delete_resume(document_id, run_id=None):
        calls.append({
            "document_id": document_id,
            "run_id": run_id
        })

    monkeypatch.setattr(
        embeddings_api,
        "delete_resume",
        mock_delete_resume
    )

    response = client.delete(
        "/api/v1/embeddings/resumes/101"
    )

    assert response.status_code == 200
    assert response.json() == {
        "message": "Resume embeddings deleted successfully",
        "document_id": 101,
        "run_id": None
    }

    assert calls == [{"document_id": 101, "run_id": None}]


def test_delete_resume_specific_run(monkeypatch):

    calls = []

    def mock_delete_resume(document_id, run_id=None):
        calls.append({
            "document_id": document_id,
            "run_id": run_id
        })

    monkeypatch.setattr(
        embeddings_api,
        "delete_resume",
        mock_delete_resume
    )

    response = client.delete(
        "/api/v1/embeddings/resumes/101?run_id=run-001"
    )

    assert response.status_code == 200
    assert response.json()["document_id"] == 101
    assert response.json()["run_id"] == "run-001"

    assert calls == [{"document_id": 101, "run_id": "run-001"}]

