from app.services.embedding_service import generate_embedding
from app.services.pinecone_service import get_resume_index


def store_text_in_pinecone(
    text: str,
    vector_id: str,
    metadata: dict | None = None
):
    """
    Generate an embedding and store it in Pinecone
    along with additional metadata.
    """

    # Step 1: Generate embedding
    embedding = generate_embedding(text)

    # Step 2: Get Pinecone index
    index = get_resume_index()

    # Step 3: Prepare metadata
    vector_metadata = {
        **(metadata or {}),
        "text": text
    }

    # Step 4: Store vector with metadata
    index.upsert(
        vectors=[
            {
                "id": vector_id,
                "values": embedding,
                "metadata": vector_metadata
            }
        ],
        namespace="resume-test"
    )

    print("Vector stored successfully!")


def search_similar_text(text: str, top_k: int = 3):
    """
    Search Pinecone for text with similar meaning.
    """

    # Generate embedding for the search query
    query_embedding = generate_embedding(text)

    # Get Pinecone index
    index = get_resume_index()

    # Search for similar vectors
    results = index.query(
        vector=query_embedding,
        top_k=top_k,
        include_metadata=True,
        namespace="resume-test"
    )

    return results

if __name__ == "__main__":

    sample_text = (
        "Java Spring Boot developer with PostgreSQL "
        "and REST API experience"
    )

    store_text_in_pinecone(
    text=sample_text,
    vector_id="test-resume-001",
    metadata={
        "employee_id": "EMP001",
        "resource_id": "RES001",
        "chunk_index": 1
    }
)

    print("\nSearching Pinecone...")

    results = search_similar_text(
        "Looking for a Java developer with database experience"
    )

    for match in results.matches:
        print("ID:", match.id)
        print("Score:", match.score)
        print("Metadata:", match.metadata)