from app.core.config import settings
from app.services.resume_service import prepare_resume_chunks
from app.services.ollama_service import generate_embeddings


def prepare_resume_embeddings(resume_text: str) -> list[dict]:
    """
    Clean resume text, split it into chunks,
    and generate embeddings for each chunk.
    """

    chunks = prepare_resume_chunks(resume_text)

    if not chunks:
        return []

    embeddings = generate_embeddings(chunks)

    if len(chunks) != len(embeddings):
        raise ValueError(
            "Number of chunks and embeddings does not match"
        )

    results = []

    for index, (chunk, embedding) in enumerate(
        zip(chunks, embeddings)
    ):

        if len(embedding) != settings.embedding_dimension:
            raise ValueError(
                f"Invalid embedding dimension for chunk {index}"
            )

        results.append({
            "chunk_index": index,
            "text": chunk,
            "embedding": embedding
        })

    return results