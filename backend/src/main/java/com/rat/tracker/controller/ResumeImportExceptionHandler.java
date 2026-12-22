package com.rat.tracker.controller;

import java.io.IOException;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.rat.tracker.dto.imports.ResumeUploadErrorResponse;
import com.rat.tracker.service.ResumeUploadException;

@RestControllerAdvice(assignableTypes = ResumeImportController.class)
public class ResumeImportExceptionHandler {

    private final long maximumFileSizeMb;

    public ResumeImportExceptionHandler(
            @Value("${app.imports.max-file-size-mb:10}") long maximumFileSizeMb) {
        this.maximumFileSizeMb = maximumFileSizeMb;
    }

    @ExceptionHandler(ResumeUploadException.class)
    public ResponseEntity<ResumeUploadErrorResponse> handleResumeUploadException(
            ResumeUploadException exception) {
        return error(
                exception.getStatus(),
                exception.getErrorCode(),
                exception.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ResumeUploadErrorResponse> handleMaxUploadSizeExceeded() {
        return error(
                HttpStatus.CONTENT_TOO_LARGE,
                "FILE_TOO_LARGE",
                "The uploaded file exceeds the maximum size of "
                        + maximumFileSizeMb + " MB");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ResumeUploadErrorResponse> handleMissingFile() {
        return error(
                HttpStatus.BAD_REQUEST,
                "FILE_REQUIRED",
                "A resume PDF file is required");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ResumeUploadErrorResponse> handleMissingFilePart() {
        return error(
                HttpStatus.BAD_REQUEST,
                "FILE_REQUIRED",
                "A resume PDF file is required");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResumeUploadErrorResponse> handleInvalidRequest() {
        return error(
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST",
                "The request contains invalid or missing fields");
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<ResumeUploadErrorResponse> handleUploadIoFailure() {
        return error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "UPLOAD_STORAGE_FAILED",
                "The uploaded file could not be read or stored");
    }

    private ResponseEntity<ResumeUploadErrorResponse> error(
            HttpStatus status,
            String errorCode,
            String message) {
        ResumeUploadErrorResponse response = new ResumeUploadErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                errorCode,
                message);
        return ResponseEntity.status(status).body(response);
    }
}
