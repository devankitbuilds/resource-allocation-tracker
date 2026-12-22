package com.rat.tracker.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.rat.tracker.dto.imports.ResumeApprovalResponse;
import com.rat.tracker.dto.imports.ResumeApproveRequest;
import com.rat.tracker.dto.imports.ResumeDraftData;
import com.rat.tracker.dto.imports.ResumeImportDetailsResponse;
import com.rat.tracker.dto.imports.ResumeImportListItem;
import com.rat.tracker.dto.imports.ResumeRejectRequest;
import com.rat.tracker.dto.imports.ResumeUploadResponse;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.service.ResumeApprovalService;
import com.rat.tracker.service.ResumeImportWorkflowService;
import com.rat.tracker.service.ResumeImportWorkflowService.StoredResumeFile;
import com.rat.tracker.service.ResumeUploadService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/imports")
@RequiredArgsConstructor
@Validated
public class ResumeImportController {

    private final ResumeUploadService resumeUploadService;
    private final ResumeImportWorkflowService workflowService;
    private final ResumeApprovalService approvalService;

    @PostMapping(path = "/resumes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ResumeUploadResponse>> uploadResume(
            @RequestParam("file") List<MultipartFile> files,
            Authentication authentication) throws IOException {
        List<ResumeUploadResponse> response =
                resumeUploadService.uploadResumes(files, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<ResumeImportListItem> listImports(
            @RequestParam(required = false) ImportStatus status,
            Pageable pageable) {
        return workflowService.list(status, pageable);
    }

    @GetMapping("/{importId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResumeImportDetailsResponse getImport(@PathVariable Long importId) {
        return workflowService.get(importId);
    }

    @PutMapping("/{importId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResumeImportDetailsResponse updateDraft(
            @PathVariable Long importId,
            @Valid @RequestBody ResumeDraftData updatedData,
            Authentication authentication) {
        return workflowService.updateDraft(importId, updatedData, authentication.getName());
    }

    @PostMapping("/{importId}/reparse")
    @PreAuthorize("hasRole('ADMIN')")
    public ResumeImportDetailsResponse reparse(
            @PathVariable Long importId,
            Authentication authentication) {
        return workflowService.reparse(importId, authentication.getName());
    }

    @PostMapping("/{importId}/reextract")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> reextract(
            @PathVariable Long importId,
            Authentication authentication) {
        workflowService.requestReextraction(importId, authentication.getName());
        return ResponseEntity.accepted().build();
    }

    @GetMapping(path = "/{importId}/file", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<InputStreamResource> getOriginalFile(@PathVariable Long importId)
            throws IOException {
        StoredResumeFile file = workflowService.openOriginalFile(importId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(new InputStreamResource(file.content()));
    }

    @PostMapping("/{importId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResumeApprovalResponse approve(
            @PathVariable Long importId,
            @Valid @RequestBody ResumeApproveRequest request,
            Authentication authentication) {
        return approvalService.approve(importId, request, authentication.getName());
    }

    @PostMapping("/{importId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResumeApprovalResponse reject(
            @PathVariable Long importId,
            @Valid @RequestBody(required = false) ResumeRejectRequest request,
            Authentication authentication) {
        return approvalService.reject(
                importId,
                request == null ? new ResumeRejectRequest(null) : request,
                authentication.getName());
    }
}
