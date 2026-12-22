package com.rat.tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rat.tracker.dto.imports.ResumeApproveRequest;
import com.rat.tracker.dto.imports.ResumeDraftData;
import com.rat.tracker.entity.AppUser;
import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.entity.Resource;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.DuplicateAction;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.repository.AuditLogRepository;
import com.rat.tracker.repository.ResourceRepository;
import com.rat.tracker.repository.ResourceSkillRepository;
import com.rat.tracker.repository.SkillRepository;

class ResumeApprovalServiceTests {

    private static final String REVIEWER_EMAIL = "reviewer@example.invalid";

    private final ResumeImportWorkflowService workflowService =
            org.mockito.Mockito.mock(ResumeImportWorkflowService.class);
    private final ResourceRepository resourceRepository =
            org.mockito.Mockito.mock(ResourceRepository.class);
    private final ResourceSkillRepository resourceSkillRepository =
            org.mockito.Mockito.mock(ResourceSkillRepository.class);
    private final SkillRepository skillRepository = org.mockito.Mockito.mock(SkillRepository.class);
    private final AuditLogRepository auditLogRepository = org.mockito.Mockito.mock(AuditLogRepository.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ResumeApprovalService service = new ResumeApprovalService(
            workflowService,
            resourceRepository,
            resourceSkillRepository,
            skillRepository,
            auditLogRepository,
            objectMapper);
    private final ImportProfile profile = new ImportProfile();
    private final SourceDocument document = new SourceDocument();
    private final AppUser reviewer = new AppUser();

    @BeforeEach
    void setUp() {
        profile.setId(7L);
        document.setId(12L);
        document.setUploadStatus(ImportStatus.EXTRACTED);
        profile.setSourceDocument(document);
        profile.setExtractedData(objectMapper.valueToTree(new ResumeDraftData(
                null,
                "Sample Candidate",
                "candidate@example.invalid",
                null,
                null,
                BigDecimal.ZERO,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of())));
        profile.setConfidence(objectMapper.createObjectNode());
        reviewer.setId(3L);
        reviewer.setEmail(REVIEWER_EMAIL);
        when(workflowService.requireProfileForUpdate(7L)).thenReturn(profile);
        when(workflowService.requireReviewer(REVIEWER_EMAIL)).thenReturn(reviewer);
        when(skillRepository.findAll()).thenReturn(List.of());
        when(resourceSkillRepository.findByResourceId(21L)).thenReturn(List.of());
        when(resourceRepository.saveAndFlush(any(Resource.class))).thenAnswer(invocation -> {
            Resource resource = invocation.getArgument(0);
            resource.setId(21L);
            return resource;
        });
    }

    @Test
    void approvesValidatedDraftAsPdfAndLinksTheSourceDocument() {
        when(resourceRepository.findByEmployeeIdForUpdate("EMP-1")).thenReturn(Optional.empty());
        when(resourceRepository.findByEmailForUpdate("candidate@example.invalid")).thenReturn(Optional.empty());

        var response = service.approve(
                7L,
                new ResumeApproveRequest("EMP-1", null),
                REVIEWER_EMAIL);

        assertEquals(ImportStatus.APPROVED, response.status());
        assertEquals(21L, response.resourceId());
        assertEquals("EMP-1", profile.getExtractedData().path("employeeId").asText());
        assertEquals(ImportStatus.APPROVED, document.getUploadStatus());
        verify(resourceRepository).saveAndFlush(any(Resource.class));
        verify(resourceSkillRepository, never()).save(any());
    }

    @Test
    void duplicateSkipRejectsImportWithoutCreatingOrChangingAResource() {
        Resource existing = new Resource();
        existing.setId(21L);
        when(resourceRepository.findByEmployeeIdForUpdate("EMP-1")).thenReturn(Optional.of(existing));
        when(resourceRepository.findByEmailForUpdate("candidate@example.invalid")).thenReturn(Optional.of(existing));

        var response = service.approve(
                7L,
                new ResumeApproveRequest("EMP-1", DuplicateAction.SKIP),
                REVIEWER_EMAIL);

        assertEquals(ImportStatus.REJECTED, response.status());
        assertNull(response.resourceId());
        assertEquals("duplicate, skipped", profile.getRejectReason());
        assertEquals(ImportStatus.REJECTED, document.getUploadStatus());
        verify(resourceRepository, never()).saveAndFlush(any(Resource.class));
    }

    @Test
    void refusesConflictingEmployeeIdAndEmailMatches() {
        Resource employeeMatch = new Resource();
        employeeMatch.setId(21L);
        Resource emailMatch = new Resource();
        emailMatch.setId(22L);
        when(resourceRepository.findByEmployeeIdForUpdate("EMP-1")).thenReturn(Optional.of(employeeMatch));
        when(resourceRepository.findByEmailForUpdate("candidate@example.invalid")).thenReturn(Optional.of(emailMatch));

        ResumeUploadException exception = assertThrows(
                ResumeUploadException.class,
                () -> service.approve(
                        7L,
                        new ResumeApproveRequest("EMP-1", DuplicateAction.REPLACE),
                        REVIEWER_EMAIL));

        assertEquals("DUPLICATE_CONFLICT", exception.getErrorCode());
        verify(resourceRepository, never()).saveAndFlush(any(Resource.class));
    }
}
