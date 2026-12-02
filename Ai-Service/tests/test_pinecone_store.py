
from unittest.mock import MagicMock, patch

from app.vector_stores.pinecone_store import PineconeVectorStore


def test_upsert_empty_vectors():
    with patch(
        "app.vector_stores.pinecone_store.get_pinecone_index"
    ) as mock_get_index:

        mock_index = MagicMock()
        mock_get_index.return_value = mock_index

        store = PineconeVectorStore()

        store.upsert([])

        mock_index.documents.upsert.assert_not_called()


def test_upsert_vectors():
    with patch(
        "app.vector_stores.pinecone_store.get_pinecone_index"
    ) as mock_get_index:

        mock_index = MagicMock()
        mock_get_index.return_value = mock_index

        store = PineconeVectorStore()

        vectors = [
            {
                "id": "12:run-001:0",
                "embedding": [0.1, 0.2, 0.3],
                "text": "Experienced Python developer",
                "document_id": 12,
                "resource_id": 45,
                "employee_id": "EMP1024",
                "run_id": "run-001",
                "chunk_index": 0
            }
        ]

        store.upsert(vectors)

        mock_index.documents.upsert.assert_called_once_with(
            namespace="resumes",
            documents=[
                {
                    "_id": "12:run-001:0",
                    "embedding": [0.1, 0.2, 0.3],
                    "chunk_text": "Experienced Python developer",
                    "title": "Resume 12",
                    "document_id": 12,
                    "resource_id": 45,
                    "employee_id": "EMP1024",
                    "run_id": "run-001",
                    "chunk_index": 0
                }
            ]
        )





def test_search_vectors():
    with patch(
        "app.vector_stores.pinecone_store.get_pinecone_index"
    ) as mock_get_index:

        mock_index = MagicMock()
        mock_get_index.return_value = mock_index

        # Simulate Pinecone's search response
        mock_document = MagicMock()
        mock_document.id = "12:run-001:0"
        mock_document.score = 0.95
        mock_document.get.side_effect = lambda key: {
            "chunk_text": "Experienced Python developer",
            "document_id": 12,
            "resource_id": 45,
            "employee_id": "EMP1024",
            "run_id": "run-001",
            "chunk_index": 0
        }.get(key)

        mock_index.documents.search.return_value.matches = [
            mock_document
        ]

        store = PineconeVectorStore()

        results = store.search(
            query_vector=[0.1, 0.2, 0.3],
            top_k=5,
            filters={"document_id": {"$eq": 12}}
        )

        assert len(results) == 1
        assert results[0]["id"] == "12:run-001:0"
        assert results[0]["score"] == 0.95
        assert results[0]["text"] == "Experienced Python developer"
        assert results[0]["document_id"] == 12
        assert results[0]["resource_id"] == 45

        mock_index.documents.search.assert_called_once()



def test_delete_by_document():
    with patch(
        "app.vector_stores.pinecone_store.get_pinecone_index"
    ) as mock_get_index:

        mock_index = MagicMock()
        mock_get_index.return_value = mock_index

        store = PineconeVectorStore()

        store.delete_by_document(document_id=12)

        mock_index.documents.delete.assert_called_once_with(
            namespace="resumes",
            filter={
                "document_id": {"$eq": 12}
            }
        )


def test_delete_by_document_and_run_id():
    with patch(
        "app.vector_stores.pinecone_store.get_pinecone_index"
    ) as mock_get_index:

        mock_index = MagicMock()
        mock_get_index.return_value = mock_index

        store = PineconeVectorStore()

        store.delete_by_document(
            document_id=12,
            run_id="run-001"
        )

        mock_index.documents.delete.assert_called_once_with(
            namespace="resumes",
            filter={
                "$and": [
                    {"document_id": {"$eq": 12}},
                    {"run_id": {"$eq": "run-001"}}
                ]
            }
        )
