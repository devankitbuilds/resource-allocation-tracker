from fastapi import APIRouter

from app.models.schemas import ChatRequest, ChatResponse
from app.services.ollama_service import generate_chat_response
from app.core.config import settings


router = APIRouter(
    prefix="/api/v1",
    tags=["AI Chat"]
)


@router.post("/chat", response_model=ChatResponse)
def chat(request: ChatRequest):

    answer = generate_chat_response(request.message)

    return ChatResponse(
        answer=answer,
        model=settings.llm_model
    )