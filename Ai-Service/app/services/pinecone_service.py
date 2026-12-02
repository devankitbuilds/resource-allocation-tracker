from pinecone import Pinecone

from app.core.config import settings


# Initialize Pinecone client
pinecone_client = Pinecone(
    api_key=settings.pinecone_api_key
)


# Connect to the configured index
pinecone_index = pinecone_client.index(
    name=settings.pinecone_index_name
)


def get_pinecone_index():
    """
    Return the configured Pinecone index client.
    """
    return pinecone_index