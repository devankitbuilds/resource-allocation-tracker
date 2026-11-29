
from app.services.chunking_service import chunk_resume_text


sample_resume = """
Arijit Kumar Nandi

Professional Summary:
Java Developer with knowledge of Java, Spring Boot,
REST APIs and PostgreSQL.

Technical Skills:
Java, Spring Boot, Python, PostgreSQL, MySQL,
Git, GitHub and REST API development.

Projects:
Developed a Resource Allocation Tracker using
Java Spring Boot, Python, FastAPI and Pinecone.

Experience:
Worked on backend development and AI integration.
"""


chunks = chunk_resume_text(
    sample_resume * 15,
    chunk_size=300,
    chunk_overlap=50
)

print("Total chunks:", len(chunks))

for index, chunk in enumerate(chunks, start=1):
    print(f"\n--- Chunk {index} ---")
    print(chunk)
