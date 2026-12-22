# resource-allocation-tracker

## Resume storage and OCR providers

The backend defaults to local file storage and Tesseract OCR for development. AWS providers are selected independently:

- Set `APP_STORAGE_TYPE=s3` and `APP_STORAGE_S3_BUCKET` to use Amazon S3.
- Set `APP_OCR_PROVIDER=textract` to use Amazon Textract for scanned-page OCR.
- Set `AWS_REGION` to the AWS region (defaults to `us-east-1`).

Use the AWS SDK default credential provider chain (for example, an IAM role or a local AWS profile). Do not put AWS credentials in source files. With the default settings, no AWS credentials or account are required.