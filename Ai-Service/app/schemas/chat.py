
from pydantic import BaseModel, Field


class ChatRequest(BaseModel):
    question: str = Field(
        ...,
        min_length=1,
        description="Question asked by the user"
    )


class ChatResponse(BaseModel):
    answer: str
    sources: list[str] = Field(default_factory=list)
