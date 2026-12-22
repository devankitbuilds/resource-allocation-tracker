package com.rat.tracker.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rat.tracker.dto.imports.ResumeDraftData;
import com.rat.tracker.dto.imports.ResumeImportDetailsResponse;
import com.rat.tracker.dto.imports.ResumeImportListItem;
import com.rat.tracker.entity.AppUser;
import com.rat.tracker.entity.AuditLog;
import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.parser.ParsedResume;
import com.rat.tracker.parser.ResumeParser;
import com.rat.tracker.repository.AppUserRepository;
import com.rat.tracker.repository.AuditLogRepository;
import com.rat.tracker.repository.ImportProfileRepository;
import com.rat.tracker.storage.FileStorageService;

@Service
public class ResumeImportWorkflowService {

    private static final Set<String> DRAFT_FIELDS = Set.of(
            "employeeId",
            "name",
            "email",
            "phone",
            "designation",
            "experienceYears",
            "skills",
            "projects",
            "education",
            "certifications",
            "additionalDetails");

    private final ImportProfileRepository importProfileRepository;
    private final AppUserRepository appUserRepository;
    private final AuditLogRepository auditLogRepository;
    private final FileStorageService fileStorageService;
    private final ResumeParser resumeParser;
    private final ObjectMapper objectMapper;
    private final org.springframework.context.ApplicationEventPublisher applicationEventPublisher;

    public ResumeImportWorkflowService(
            ImportProfileRepository importProfileRepository,
            AppUserRepository appUserRepository,
            AuditLogRepository auditLogRepository,
            FileStorageService fileStorageService,
            ResumeParser resumeParser,
            ObjectMapper objectMapper,
            org.springframework.context.ApplicationEventPublisher applicationEventPublisher) {
        this.importProfileRepository = importProfileRepository;
        this.appUserRepository = appUserRepository;
        this.auditLogRepository = auditLogRepository;
        this.fileStorageService = fileStorageService;
        this.resumeParser = resumeParser;
        this.objectMapper = objectMapper;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Transactional(readOnly = true)
    public Page<ResumeImportListItem> list(ImportStatus status, Pageable pageable) {
        Page<ImportProfile> profiles = status == null
                ? importProfileRepository.findAll(pageable)
                : importProfileRepository.findBySourceDocumentUploadStatus(status, pageable);
        return profiles.map(this::toListItem);
    }

    @Transactional(readOnly = true)
    public ResumeImportDetailsResponse get(Long importId) {
        return toDetails(requireProfile(importId));
    }

    @Transactional
    public ResumeImportDetailsResponse updateDraft(
            Long importId,
            ResumeDraftData updatedData,
            String reviewerEmail) {
        ImportProfile profile = requireProfileForUpdate(importId);
        ensureStatus(profile, ImportStatus.EXTRACTED, "Only extracted imports can be edited");
        ObjectNode dataNode = objectMapper.valueToTree(updatedData);
        normalizeAdditionalDetails(dataNode);
        ObjectNode confidence = profile.getConfidence() == null
                ? objectMapper.createObjectNode()
                : profile.getConfidence().deepCopy();

        ArrayNode changedFields = objectMapper.createArrayNode();
        ArrayNode reviewedFields = getReviewedFields(confidence);
        Set<String> reviewed = new HashSet<>();
        reviewedFields.forEach(field -> reviewed.add(field.asText()));

        for (String field : DRAFT_FIELDS) {
            JsonNode oldValue = profile.getExtractedData() == null
                    ? null
                    : profile.getExtractedData().get(field);
            JsonNode newValue = dataNode.get(field);
            if (!Objects.equals(oldValue, newValue)) {
                changedFields.add(field);
                if (reviewed.add(field)) {
                    reviewedFields.add(field);
                }
                confidence.put(field, field.equals("additionalDetails") ? "LOW" : "HIGH");
            }
        }

        profile.setExtractedData(dataNode);
        confidence.set("reviewedFields", reviewedFields);
        profile.setConfidence(confidence);
        if (changedFields.size() > 0) {
            writeAudit(profile.getSourceDocument(), reviewerEmail, "DRAFT_EDITED", changedFields);
        }
        return toDetails(profile);
    }

    @Transactional
    public ResumeImportDetailsResponse reparse(Long importId, String reviewerEmail) {
        ImportProfile profile = requireProfileForUpdate(importId);
        ensureStatus(profile, ImportStatus.EXTRACTED, "Only extracted imports can be reparsed");
        if (profile.getExtractedText() == null || profile.getExtractedText().isBlank()) {
            throw workflowError(HttpStatus.CONFLICT, "EXTRACTED_TEXT_MISSING", "No extracted text is available");
        }

        ParsedResume parsed = resumeParser.parse(
                profile.getSourceDocument().getFileName(),
                profile.getExtractedText());
        ObjectNode nextData = parsed.extractedData().deepCopy();
        ObjectNode nextConfidence = parsed.confidence().deepCopy();
        ObjectNode previousData = profile.getExtractedData() == null
                ? objectMapper.createObjectNode()
                : profile.getExtractedData().deepCopy();
        ObjectNode previousConfidence = profile.getConfidence() == null
                ? objectMapper.createObjectNode()
                : profile.getConfidence().deepCopy();
        ArrayNode reviewedFields = getReviewedFields(previousConfidence);

        for (JsonNode reviewedField : reviewedFields) {
            String field = reviewedField.asText();
            if (DRAFT_FIELDS.contains(field) && previousData.has(field)) {
                nextData.set(field, previousData.get(field).deepCopy());
                if (!field.equals("additionalDetails") && previousConfidence.has(field)) {
                    nextConfidence.set(field, previousConfidence.get(field).deepCopy());
                }
            }
        }
        nextConfidence.set("reviewedFields", reviewedFields);
        normalizeAdditionalDetails(nextData);
        profile.setExtractedData(nextData);
        profile.setConfidence(nextConfidence);
        writeAudit(
                profile.getSourceDocument(),
                reviewerEmail,
                "DRAFT_REPARSED",
                objectMapper.createArrayNode());
        return toDetails(profile);
    }

    @Transactional
    public void requestReextraction(Long importId, String reviewerEmail) {
        ImportProfile profile = requireProfileForUpdate(importId);
        ImportStatus status = profile.getSourceDocument().getUploadStatus();
        if (status != ImportStatus.FAILED && status != ImportStatus.NEEDS_OCR) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "INVALID_IMPORT_STATUS",
                    "Only failed or OCR-needed imports can be re-extracted");
        }
        profile.setExtractionMethod(null);
        profile.setExtractedText(null);
        profile.setExtractedData(null);
        profile.setConfidence(null);
        profile.getSourceDocument().setErrorMessage(null);
        profile.getSourceDocument().setUploadStatus(ImportStatus.UPLOADED);
        ArrayNode changedFields = objectMapper.createArrayNode().add("status");
        writeAudit(profile.getSourceDocument(), reviewerEmail, "REEXTRACTION_REQUESTED", changedFields);
        applicationEventPublisher.publishEvent(
                new ResumeUploadedEvent(profile.getSourceDocument().getId()));
    }

    @Transactional(readOnly = true)
    public StoredResumeFile openOriginalFile(Long importId) throws IOException {
        ImportProfile profile = requireProfile(importId);
        SourceDocument document = profile.getSourceDocument();
        if (document.getS3Key() == null || document.getS3Key().isBlank()) {
            throw workflowError(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "The original PDF is unavailable");
        }
        return new StoredResumeFile(document.getFileName(), fileStorageService.read(document.getS3Key()));
    }

    @Transactional(readOnly = true)
    public ImportProfile requireProfile(Long importId) {
        return importProfileRepository.findById(importId)
                .orElseThrow(() -> workflowError(HttpStatus.NOT_FOUND, "IMPORT_NOT_FOUND", "Import was not found"));
    }

    @Transactional
    public ImportProfile requireProfileForUpdate(Long importId) {
        return importProfileRepository.findByIdForUpdate(importId)
                .orElseThrow(() -> workflowError(HttpStatus.NOT_FOUND, "IMPORT_NOT_FOUND", "Import was not found"));
    }

    public AppUser requireReviewer(String reviewerEmail) {
        return appUserRepository.findByEmailIgnoreCase(reviewerEmail)
                .orElseThrow(() -> workflowError(
                        HttpStatus.UNAUTHORIZED,
                        "REVIEWER_NOT_FOUND",
                        "The authenticated reviewer could not be found"));
    }

    public void writeAudit(
            SourceDocument document,
            String reviewerEmail,
            String action,
            ArrayNode changedFields) {
        AppUser reviewer = requireReviewer(reviewerEmail);
        AuditLog auditLog = new AuditLog();
        auditLog.setEntity("SOURCE_DOCUMENT");
        auditLog.setEntityId(document.getId());
        auditLog.setAction(action);
        auditLog.setChangedBy(reviewer);
        ObjectNode event = objectMapper.createObjectNode();
        event.put("status", document.getUploadStatus().name());
        event.set("changedFields", changedFields);
        auditLog.setNewValue(event);
        auditLogRepository.save(auditLog);
    }

    private ResumeImportListItem toListItem(ImportProfile profile) {
        SourceDocument document = profile.getSourceDocument();
        return new ResumeImportListItem(
                profile.getId(),
                document.getId(),
                document.getFileName(),
                document.getUploadStatus(),
                document.getErrorMessage());
    }

    private ResumeImportDetailsResponse toDetails(ImportProfile profile) {
        SourceDocument document = profile.getSourceDocument();
        ResumeDraftData data = profile.getExtractedData() == null
                ? null
                : toDraftData(profile.getExtractedData());
        JsonNode confidence = profile.getConfidence() == null
                ? null
                : profile.getConfidence().deepCopy();
        return new ResumeImportDetailsResponse(
                profile.getId(),
                document.getId(),
                document.getFileName(),
                document.getUploadStatus(),
                document.getErrorMessage(),
                profile.getExtractionMethod(),
                data,
                confidence);
    }

    private ResumeDraftData toDraftData(JsonNode data) {
        try {
            return objectMapper.treeToValue(data, ResumeDraftData.class);
        } catch (IOException exception) {
            throw workflowError(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "INVALID_STORED_DRAFT",
                    "The stored import draft could not be read");
        }
    }

    private ArrayNode getReviewedFields(ObjectNode confidence) {
        JsonNode current = confidence.get("reviewedFields");
        ArrayNode fields = objectMapper.createArrayNode();
        if (current != null && current.isArray()) {
            current.forEach(field -> fields.add(field.asText()));
        }
        return fields;
    }

    private void normalizeAdditionalDetails(ObjectNode data) {
        JsonNode current = data.get("additionalDetails");
        ArrayNode normalized = objectMapper.createArrayNode();
        if (current != null && current.isArray()) {
            for (JsonNode item : current) {
                JsonNode label = item.path("label");
                JsonNode value = item.path("value");
                if (!label.isTextual() || !value.isTextual()) {
                    throw workflowError(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_ADDITIONAL_DETAIL",
                            "Each additional detail needs a label and value");
                }
                ObjectNode detail = objectMapper.createObjectNode();
                detail.set("label", label.deepCopy());
                detail.set("value", value.deepCopy());
                detail.put("confidence", "LOW");
                normalized.add(detail);
            }
        }
        data.set("additionalDetails", normalized);
    }

    private void ensureStatus(ImportProfile profile, ImportStatus expected, String message) {
        if (profile.getSourceDocument().getUploadStatus() != expected) {
            throw workflowError(HttpStatus.CONFLICT, "INVALID_IMPORT_STATUS", message);
        }
    }

    private ResumeUploadException workflowError(HttpStatus status, String code, String message) {
        return new ResumeUploadException(status, code, message);
    }

    public record StoredResumeFile(String fileName, InputStream content) {
    }

}
