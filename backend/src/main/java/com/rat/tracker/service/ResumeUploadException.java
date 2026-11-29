package com.rat.tracker.service;

import org.springframework.http.HttpStatus;

import lombok.Getter;

@Getter
public class ResumeUploadException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public ResumeUploadException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }
}
