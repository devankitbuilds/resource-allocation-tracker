
from typing import Protocol


class VectorStore(Protocol):
    """
    Common interface for vector database implementations.

    Each vector must contain:
    - id: Unique vector identifier
    - document_id: Source resume document ID
    - resource_id: Resource ID
    - employee_id: Employee identifier
    - run_id: Indexing run identifier
    - chunk_index: Position of the chunk
    - text: Original chunk text
    - embedding: Generated embedding vector
    """

    def upsert(self, vectors: list[dict]) -> None:
        """Insert or update resume chunk vectors."""
        ...

    def search(
        self,
        query_vector: list[float],
        top_k: int = 5,
        filters: dict | None = None
    ) -> list[dict]:
        """Search resume chunks using vector similarity."""
        ...

    def delete_by_document(
        self,
        document_id: int,
        run_id: str | None = None
    ) -> None:
        """Delete all chunks for a document or a specific indexing run."""
        ...
