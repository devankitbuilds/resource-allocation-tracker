
ALTER TABLE import_profile
    DROP CONSTRAINT chk_import_profile_extraction_method;

ALTER TABLE import_profile
    ADD CONSTRAINT chk_import_profile_extraction_method
    CHECK (
        extraction_method IS NULL
        OR extraction_method IN (
            'PDFBOX',
            'PDFBOX_TESSERACT',
            'PDFBOX_TEXTRACT'
        )
    );
