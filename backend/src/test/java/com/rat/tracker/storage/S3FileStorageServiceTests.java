package com.rat.tracker.storage;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.core.ResponseInputStream;

class S3FileStorageServiceTests {

    @Test
    void savesFileInBucketWithGeneratedStorageKey() throws Exception {
        S3Client s3Client = mock(S3Client.class);
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenReturn(PutObjectResponse.builder().build());
        S3FileStorageService storage = new S3FileStorageService(s3Client, "resume-bucket");

        String storageKey = storage.save(new ByteArrayInputStream(
                "resume content".getBytes(StandardCharsets.UTF_8)));

        assertTrue(storageKey.matches("\\d{4}/\\d{2}/[0-9a-fA-F-]{36}"));
        ArgumentCaptor<PutObjectRequest> requestCaptor =
                ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(requestCaptor.capture(), any(RequestBody.class));
        assertEquals("resume-bucket", requestCaptor.getValue().bucket());
        assertEquals(storageKey, requestCaptor.getValue().key());
    }

    @Test
    void returnsFalseWhenObjectDoesNotExist() {
        S3Client s3Client = mock(S3Client.class);
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(S3Exception.builder().statusCode(404).build());
        S3FileStorageService storage = new S3FileStorageService(s3Client, "resume-bucket");

        assertFalse(storage.exists("2026/12/missing-object"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void readsAndDeletesObjectUsingItsStorageKey() throws Exception {
        S3Client s3Client = mock(S3Client.class);
        ResponseInputStream<GetObjectResponse> response =
                mock(ResponseInputStream.class);
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(response);
        S3FileStorageService storage = new S3FileStorageService(s3Client, "resume-bucket");

        assertSame(response, storage.read("2026/12/resume-object"));
        storage.delete("2026/12/resume-object");

        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void rejectsUnsafeStorageKeys() {
        S3FileStorageService storage =
                new S3FileStorageService(mock(S3Client.class), "resume-bucket");

        assertThrows(IllegalArgumentException.class, () -> storage.exists("../outside"));
        assertThrows(IllegalArgumentException.class, () -> storage.exists("/absolute/key"));
    }

    @Test
    void requiresBucketWhenSelected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new S3FileStorageService(mock(S3Client.class), " "));
    }
}
