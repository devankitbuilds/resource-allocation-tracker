from pydantic import BaseModel, Field


# Chat API schemas

class ChatRequest(BaseModel):
    message: str = Field(
        ...,
        min_length=1,
        description="Question sent to the AI assistant"
    )


class ChatResponse(BaseModel):
    answer: str
    model: str


# Embedding API schemas

class EmbeddingRequest(BaseModel):
    text: str = Field(
        ...,
        min_length=1,
        description="Text to convert into an embedding"
    )


class EmbeddingResponse(BaseModel):
    embedding: list[float]
    dimensions: int



# Resume ingestion API schemas


class ResumeIngestionRequest(BaseModel):
    document_id: int = Field(
        ...,
        gt=0,
        description="Source document ID"
    )

    resource_id: int = Field(
        ...,
        gt=0,
        description="Created resource ID"
    )

    employee_id: str = Field(
        ...,
        min_length=1,
        description="Employee identifier"
    )

    run_id: str = Field(
        ...,
        min_length=1,
        description="Unique indexing run identifier"
    )

    resume_text: str = Field(
        ...,
        min_length=1,
        description="Redacted extracted resume text"
    )

    skills: list[str] = Field(
        default_factory=list,
        description="Normalised resume skills"
    )


class ResumeIngestionResponse(BaseModel):
    document_id: int
    run_id: str
    chunks_indexed: int
