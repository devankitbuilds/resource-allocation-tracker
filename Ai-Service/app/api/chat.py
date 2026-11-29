
from fastapi import APIRouter, HTTPException

from app.schemas.chat import ChatRequest, ChatResponse
from app.services.ollama_service import generate_chat_response
from app.services.vector_store_service import search_similar_text

router = APIRouter()


@router.post("/chat", response_model=ChatResponse)
def chat(request: ChatRequest):

    try:
        # Step 1: Retrieve relevant resume information
        results = search_similar_text(
            text=request.question,
            top_k=3
        )

        # Step 2: Extract text from retrieved matches
        context_chunks = []
        sources = []

        for match in results.matches:
            metadata = match.metadata or {}

            resume_text = metadata.get("text")

            if resume_text:
                context_chunks.append(resume_text)

            resource_id = metadata.get("resource_id")

            if resource_id and resource_id not in sources:
                sources.append(resource_id)

        # Step 3: Combine retrieved resume information
        context = "\n\n".join(context_chunks)

        # Step 4: Build the RAG prompt
        prompt = f"""
You are an AI assistant for a Resource Allocation Tracker.

Answer the user's question using only the resume information
provided in the context below.

If the answer is not available in the context, clearly say
that the available resume information does not contain the answer.

Do not invent employee details or skills.

Context:
{context}

User Question:
{request.question}

Answer:
"""

        # Step 5: Generate the response using Ollama
        answer = generate_chat_response(prompt)

        # Step 6: Return answer and source resource IDs
        return ChatResponse(
            answer=answer,
            sources=sources
        )

    except Exception as e:
        raise HTTPException(
            status_code=500,
            detail=f"AI service error: {str(e)}"
        )