
from app.services.ollama_service import generate_embedding
from app.vector_stores.pinecone_store import PineconeVectorStore


query = "Find a Python developer with FastAPI experience"

# Generate embedding for the search query
query_embedding = generate_embedding(query)

# Search Pinecone
vector_store = PineconeVectorStore()

results = vector_store.search(
    query_vector=query_embedding,
    top_k=5,
    filters={
        "document_id": {"$eq": 999001},
        "run_id": {"$eq": "test-run-001"}
    }
)

print("Search results:")

for result in results:
    print("\nDocument ID:", result["document_id"])
    print("Run ID:", result["run_id"])
    print("Similarity score:", result["score"])
    print("Resume text:", result["text"])
