
from fastapi import APIRouter

from app.models.schemas import (
    EmbeddingRequest,
    EmbeddingResponse,
    ResumeIngestionRequest,
    ResumeIngestionResponse
)
from app.services.ollama_service import generate_embedding
from app.services.resume_ingestion_service import (ingest_resume,delete_resume)


router = APIRouter(
    prefix="/api/v1",
    tags=["AI Embeddings"]
)


@router.post("/embeddings", response_model=EmbeddingResponse)
def create_embedding(request: EmbeddingRequest):

    embedding = generate_embedding(request.text)

    return EmbeddingResponse(
        embedding=embedding,
        dimensions=len(embedding)
    )


@router.post(
    "/embeddings/resumes",
    response_model=ResumeIngestionResponse
)
def create_resume_embeddings(request: ResumeIngestionRequest):

    chunks_indexed = ingest_resume(
        document_id=request.document_id,
        resource_id=request.resource_id,
        employee_id=request.employee_id,
        run_id=request.run_id,
        resume_text=request.resume_text
    )

    return ResumeIngestionResponse(
        document_id=request.document_id,
        run_id=request.run_id,
        chunks_indexed=chunks_indexed
    )




@router.delete("/embeddings/resumes/{document_id}")
def remove_resume_embeddings(
    document_id: int,
    run_id: str | None = None
):
    delete_resume(
        document_id=document_id,
        run_id=run_id
    )

    return {
        "message": "Resume embeddings deleted successfully",
        "document_id": document_id,
        "run_id": run_id
    }

