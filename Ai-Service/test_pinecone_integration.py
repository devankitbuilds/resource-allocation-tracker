
from app.services.resume_ingestion_service import ingest_resume

result = ingest_resume(
    document_id=999001,
    resource_id=888001,
    employee_id="TEST_EMP_001",
    run_id="test-run-001",
    resume_text="""
    Python Developer

    Skills: Python, FastAPI, PostgreSQL, React.

    Experience: 2 years of software development.

    Projects: Developed REST APIs using FastAPI
    and PostgreSQL.
    """
)

print("Chunks indexed:", result)
