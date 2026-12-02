
from app.services.resume_pipeline import prepare_resume_embeddings
from app.vector_stores.pinecone_store import PineconeVectorStore


def ingest_resume(
    document_id: int,
    resource_id: int,
    employee_id: str,
    run_id: str,
    resume_text: str
) -> int:
    """
    Process a resume and store its embeddings in Pinecone.

    Returns the number of chunks indexed.
    """

    # Step 1: Generate chunks and embeddings
    chunks = prepare_resume_embeddings(resume_text)

    if not chunks:
        return 0

    # Step 2: Attach metadata and unique IDs
    vectors = []

    for chunk in chunks:
        chunk_index = chunk["chunk_index"]

        vectors.append({
            "id": f"{document_id}:{run_id}:{chunk_index}",
            "document_id": document_id,
            "resource_id": resource_id,
            "employee_id": employee_id,
            "run_id": run_id,
            "chunk_index": chunk_index,
            "text": chunk["text"],
            "embedding": chunk["embedding"]
        })

    # Step 3: Store vectors in Pinecone
    vector_store = PineconeVectorStore()
    vector_store.upsert(vectors)

    return len(vectors)




def delete_resume(
    document_id: int,
    run_id: str | None = None
) -> None:
    """
    Delete indexed resume chunks from Pinecone.

    If run_id is provided, delete only that indexing run.
    Otherwise, delete all runs for the document.
    """

    vector_store = PineconeVectorStore()

    vector_store.delete_by_document(
        document_id=document_id,
        run_id=run_id
    )
