
from pinecone import DenseVectorQuery

from app.services.pinecone_service import get_pinecone_index
from app.vector_stores.vector_store import VectorStore


class PineconeVectorStore(VectorStore):
    """
    Pinecone implementation of the VectorStore interface.
    """

    def __init__(self, namespace: str = "resumes"):
        self.index = get_pinecone_index()
        self.namespace = namespace

    
    def upsert(self, vectors: list[dict]) -> None:
        """
        Insert or update resume chunk vectors in Pinecone.
        """
        if not vectors:
            return

        documents = []

        for vector in vectors:
            document = {
                "_id": vector["id"],
                "embedding": vector["embedding"],
                "chunk_text": vector["text"],
                "title": f"Resume {vector['document_id']}",
                "document_id": vector["document_id"],
                "resource_id": vector["resource_id"],
                "employee_id": vector["employee_id"],
                "run_id": vector["run_id"],
                "chunk_index": vector["chunk_index"]
            }

            documents.append(document)

        self.index.documents.upsert(
            namespace=self.namespace,
            documents=documents
        )

    
    def search(
        self,
        query_vector: list[float],
        top_k: int = 5,
        filters: dict | None = None
    ) -> list[dict]:
        """
        Search resume chunks using embedding similarity.
        """
        response = self.index.documents.search(
            namespace=self.namespace,
            score_by=[
                DenseVectorQuery(
                    values=query_vector,
                    field="embedding"
                )
            ],
            top_k=top_k,
            include_fields=[
                "chunk_text",
                "document_id",
                "resource_id",
                "employee_id",
                "run_id",
                "chunk_index"
            ],
            filter=filters
        )

        results = []

        for doc in response.matches:
            results.append({
                "id": doc.id,
                "score": doc.score,
                "text": doc.get("chunk_text"),
                "document_id": doc.get("document_id"),
                "resource_id": doc.get("resource_id"),
                "employee_id": doc.get("employee_id"),
                "run_id": doc.get("run_id"),
                "chunk_index": doc.get("chunk_index")
            })

        return results


    
    def delete_by_document(
        self,
        document_id: int,
        run_id: str | None = None
    ) -> None:
        """
        Delete resume chunks by document ID.
        Optionally restrict deletion to a specific indexing run.
        """

        filters = {
            "document_id": {"$eq": document_id}
        }

        if run_id is not None:
            filters = {
                "$and": [
                    {"document_id": {"$eq": document_id}},
                    {"run_id": {"$eq": run_id}}
                ]
            }

        self.index.documents.delete(
            namespace=self.namespace,
            filter=filters
        )



