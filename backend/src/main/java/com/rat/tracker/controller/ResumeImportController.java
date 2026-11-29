package com.rat.tracker.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.rat.tracker.dto.imports.ResumeUploadResponse;
import com.rat.tracker.service.ResumeUploadService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/imports")
@RequiredArgsConstructor
public class ResumeImportController {

    private final ResumeUploadService resumeUploadService;

    @PostMapping(path = "/resumes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ResumeUploadResponse>> uploadResume(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) throws IOException {
        List<ResumeUploadResponse> response =
                resumeUploadService.uploadResumes(List.of(file), authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
