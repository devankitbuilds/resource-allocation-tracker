import os
from dotenv import load_dotenv
from pinecone import Pinecone, ServerlessSpec

# Load environment variables
load_dotenv()

# Read API key
PINECONE_API_KEY = os.getenv("PINECONE_API_KEY")

if not PINECONE_API_KEY:
    raise ValueError("PINECONE_API_KEY is missing from .env")

# Initialize Pinecone client
pc = Pinecone(api_key=PINECONE_API_KEY)


def list_existing_indexes():
    """Return the names of existing Pinecone indexes."""
    indexes = pc.list_indexes()
    return indexes.names()


def create_resume_index():
    """Create the resumes index if it does not already exist."""

    index_name = "resumes"

    # Check existing indexes
    existing_indexes = list_existing_indexes()

    if index_name in existing_indexes:
        print(f"Index '{index_name}' already exists.")
        return

    # Create a new index
    pc.create_index(
        name=index_name,
        dimension=768,
        metric="cosine",
        spec=ServerlessSpec(
            cloud="aws",
            region="us-east-1"
        )
    )

    print(f"Index '{index_name}' created successfully.")

def get_resume_index():
    """Connect to and return the resumes index."""

    index = pc.Index("resumes")

    return index




if __name__ == "__main__":
    try:
        print("Connecting to Pinecone...")

        create_resume_index()

        index_names = list_existing_indexes()

        print("Connection successful!")
        print("Existing indexes:", index_names)
        resume_index = get_resume_index()
        print("Resume index connection successful!")
        print(resume_index.describe_index_stats())

    except Exception as error:
        print("Pinecone operation failed:", error)