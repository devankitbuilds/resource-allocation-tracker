
from app.services.chunking_service import chunk_resume_text
from app.services.vector_store_service import store_text_in_pinecone


def ingest_resume_text(
    resume_text: str,
    employee_id: str,
    resource_id: str
):
    """
    Divide resume text into chunks and store each chunk
    as an embedding in Pinecone.
    """

    # Step 1: Validate the input
    if not resume_text or not resume_text.strip():
        raise ValueError("Resume text cannot be empty.")

    # Step 2: Divide resume text into smaller chunks
    chunks = chunk_resume_text(resume_text)

    # Step 3: Store each chunk in Pinecone
    for index, chunk in enumerate(chunks, start=1):

        # Generate a unique ID for each chunk
        vector_id = f"{resource_id}-chunk-{index}"

        # Prepare metadata
        metadata = {
            "employee_id": employee_id,
            "resource_id": resource_id,
            "chunk_index": index
        }

        # Generate embedding and store it
        store_text_in_pinecone(
            text=chunk,
            vector_id=vector_id,
            metadata=metadata
        )

    # Step 4: Return ingestion summary
    return {
        "employee_id": employee_id,
        "resource_id": resource_id,
        "total_chunks": len(chunks),
        "status": "SUCCESS"
    }
