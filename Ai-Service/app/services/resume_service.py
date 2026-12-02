import re

from langchain_text_splitters import RecursiveCharacterTextSplitter


def clean_resume_text(text: str) -> str:
    """
    Clean extracted resume text.
    """

    # Normalize line endings
    text = text.replace("\r\n", "\n").replace("\r", "\n")

    # Remove unnecessary spaces and tabs
    text = re.sub(r"[ \t]+", " ", text)

    # Remove excessive blank lines
    text = re.sub(r"\n{3,}", "\n\n", text)

    return text.strip()


def split_resume_text(text: str) -> list[str]:
    """
    Split resume text into smaller chunks.
    """

    if not text.strip():
        return []

    splitter = RecursiveCharacterTextSplitter(
        chunk_size=1000,
        chunk_overlap=150,
        length_function=len
    )

    chunks = splitter.split_text(text)

    return chunks



def prepare_resume_chunks(text: str) -> list[str]:
    """
    Clean resume text and split it into chunks.
    """

    cleaned_text = clean_resume_text(text)

    if not cleaned_text:
        return []

    chunks = split_resume_text(cleaned_text)

    return chunks