package com.rat.tracker.storage;

import java.io.IOException;
import java.io.InputStream;
import java.time.YearMonth;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Component
@ConditionalOnProperty(prefix = "app.storage", name = "type", havingValue = "s3")
public class S3FileStorageService implements FileStorageService {

    private static final Pattern INVALID_KEY_SEGMENT = Pattern.compile("(^|/)(\\.|\\.\\.)(/|$)");

    private final S3Client s3Client;
    private final String bucket;

    public S3FileStorageService(
            S3Client s3Client,
            @Value("${app.storage.s3.bucket:}") String bucket) {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalArgumentException(
                    "S3 bucket must be configured when app.storage.type=s3");
        }
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    @Override
    public String save(InputStream content) throws IOException {
        if (content == null) {
            throw new IllegalArgumentException("File content must not be null");
        }

        String storageKey = newStorageKey();
        byte[] fileBytes = content.readAllBytes();
        try {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(storageKey)
                            .build(),
                    RequestBody.fromBytes(fileBytes));
        } catch (SdkException exception) {
            throw new IOException("S3 upload failed", exception);
        }
        return storageKey;
    }

    @Override
    public InputStream read(String storageKey) throws IOException {
        try {
            return s3Client.getObject(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(validateStorageKey(storageKey))
                    .build());
        } catch (SdkException exception) {
            throw new IOException("S3 file read failed", exception);
        }
    }

    @Override
    public void delete(String storageKey) throws IOException {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(validateStorageKey(storageKey))
                    .build());
        } catch (SdkException exception) {
            throw new IOException("S3 file deletion failed", exception);
        }
    }

    @Override
    public boolean exists(String storageKey) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(validateStorageKey(storageKey))
                    .build());
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }
            throw exception;
        }
    }

    private String newStorageKey() {
        YearMonth currentMonth = YearMonth.now();
        return currentMonth.getYear()
                + "/"
                + String.format(Locale.ROOT, "%02d", currentMonth.getMonthValue())
                + "/"
                + UUID.randomUUID();
    }

    private String validateStorageKey(String storageKey) {
        if (storageKey == null
                || storageKey.isBlank()
                || storageKey.startsWith("/")
                || storageKey.contains("\\")
                || INVALID_KEY_SEGMENT.matcher(storageKey).find()) {
            throw new IllegalArgumentException("Storage key must be a safe relative key");
        }
        return storageKey;
    }
}
