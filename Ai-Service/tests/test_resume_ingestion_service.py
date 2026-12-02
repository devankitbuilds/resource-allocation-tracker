
from unittest.mock import patch

from app.services.resume_ingestion_service import ingest_resume
from app.services.resume_ingestion_service import delete_resume


@patch("app.services.resume_ingestion_service.PineconeVectorStore")
@patch("app.services.resume_ingestion_service.prepare_resume_embeddings")
def test_ingest_resume(mock_prepare_embeddings, mock_vector_store):

    mock_prepare_embeddings.return_value = [
        {
            "chunk_index": 0,
            "text": "Experienced Java developer",
            "embedding": [0.1, 0.2, 0.3]
        },
        {
            "chunk_index": 1,
            "text": "Experienced React developer",
            "embedding": [0.4, 0.5, 0.6]
        }
    ]

    result = ingest_resume(
        document_id=12,
        resource_id=45,
        employee_id="EMP1024",
        run_id="run-001",
        resume_text="Java and React developer"
    )

    assert result == 2

    mock_prepare_embeddings.assert_called_once_with(
        "Java and React developer"
    )

    mock_vector_store.return_value.upsert.assert_called_once_with(
        [
            {
                "id": "12:run-001:0",
                "document_id": 12,
                "resource_id": 45,
                "employee_id": "EMP1024",
                "run_id": "run-001",
                "chunk_index": 0,
                "text": "Experienced Java developer",
                "embedding": [0.1, 0.2, 0.3]
            },
            {
                "id": "12:run-001:1",
                "document_id": 12,
                "resource_id": 45,
                "employee_id": "EMP1024",
                "run_id": "run-001",
                "chunk_index": 1,
                "text": "Experienced React developer",
                "embedding": [0.4, 0.5, 0.6]
            }
        ]
    )


@patch("app.services.resume_ingestion_service.PineconeVectorStore")
@patch("app.services.resume_ingestion_service.prepare_resume_embeddings")
def test_ingest_resume_with_empty_text(
    mock_prepare_embeddings,
    mock_vector_store
):

    mock_prepare_embeddings.return_value = []

    result = ingest_resume(
        document_id=12,
        resource_id=45,
        employee_id="EMP1024",
        run_id="run-001",
        resume_text=""
    )

    assert result == 0

    mock_vector_store.assert_not_called()



@patch("app.services.resume_ingestion_service.PineconeVectorStore")
def test_delete_resume_all_runs(mock_vector_store):

    delete_resume(document_id=12)

    mock_vector_store.return_value.delete_by_document.assert_called_once_with(
        document_id=12,
        run_id=None
    )


@patch("app.services.resume_ingestion_service.PineconeVectorStore")
def test_delete_resume_specific_run(mock_vector_store):

    delete_resume(
        document_id=12,
        run_id="run-001"
    )

    mock_vector_store.return_value.delete_by_document.assert_called_once_with(
        document_id=12,
        run_id="run-001"
    )

