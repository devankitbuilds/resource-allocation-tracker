
from app.services.resume_ingestion_service import ingest_resume_text


# Sample resume text
sample_resume = """
Name: Rahul Sharma

Skills: Java, Python, Spring Boot, FastAPI,
PostgreSQL, MySQL, REST API.

Experience:
Worked as a Backend Developer for 2 years.

Projects:
Developed REST APIs using Spring Boot
and worked with PostgreSQL databases.
"""

# Run resume ingestion
result = ingest_resume_text(
    resume_text=sample_resume,
    employee_id="EMP001",
    resource_id="RES001"
)

print("\nResume ingestion result:")
print(result)
