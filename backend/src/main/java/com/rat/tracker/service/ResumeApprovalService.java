package com.rat.tracker.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rat.tracker.dto.imports.ResumeApprovalResponse;
import com.rat.tracker.dto.imports.ResumeApproveRequest;
import com.rat.tracker.dto.imports.ResumeDraftData;
import com.rat.tracker.dto.imports.ResumeRejectRequest;
import com.rat.tracker.entity.AppUser;
import com.rat.tracker.entity.AuditLog;
import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.entity.Resource;
import com.rat.tracker.entity.ResourceSkill;
import com.rat.tracker.entity.ResourceSkillId;
import com.rat.tracker.entity.Skill;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.DuplicateAction;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.enums.ResourceSource;
import com.rat.tracker.enums.ResourceStatus;
import com.rat.tracker.repository.AuditLogRepository;
import com.rat.tracker.repository.ResourceRepository;
import com.rat.tracker.repository.ResourceSkillRepository;
import com.rat.tracker.repository.SkillRepository;
import com.fasterxml.jackson.core.JsonProcessingException;

@Service
public class ResumeApprovalService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "(?i)^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$");

    private final ResumeImportWorkflowService workflowService;
    private final ResourceRepository resourceRepository;
    private final ResourceSkillRepository resourceSkillRepository;
    private final SkillRepository skillRepository;
    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public ResumeApprovalService(
            ResumeImportWorkflowService workflowService,
            ResourceRepository resourceRepository,
            ResourceSkillRepository resourceSkillRepository,
            SkillRepository skillRepository,
            AuditLogRepository auditLogRepository,
            ObjectMapper objectMapper) {
        this.workflowService = workflowService;
        this.resourceRepository = resourceRepository;
        this.resourceSkillRepository = resourceSkillRepository;
        this.skillRepository = skillRepository;
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ResumeApprovalResponse approve(
            Long importId,
            ResumeApproveRequest request,
            String reviewerEmail) {
        ImportProfile profile = workflowService.requireProfileForUpdate(importId);
        SourceDocument document = profile.getSourceDocument();
        ensureStatus(document, ImportStatus.EXTRACTED);
        ResumeDraftData draft = toDraftData(profile.getExtractedData());
        ValidatedDraft validated = validateDraft(draft, request.employeeId());

        Optional<Resource> byEmployeeId = resourceRepository.findByEmployeeIdForUpdate(validated.employeeId());
        Optional<Resource> byEmail = resourceRepository.findByEmailForUpdate(validated.email());
        if (byEmployeeId.isPresent()
                && byEmail.isPresent()
                && !byEmployeeId.get().getId().equals(byEmail.get().getId())) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_CONFLICT",
                    "Employee ID and email match different resources");
        }

        Resource existing = byEmployeeId.or(() -> byEmail).orElse(null);
        if (existing != null && request.duplicateAction() == null) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_DECISION_REQUIRED",
                    "A duplicate resource was found; choose MERGE, REPLACE or SKIP");
        }
        if (existing == null && request.duplicateAction() != null) {
            throw workflowError(
                    HttpStatus.BAD_REQUEST,
                    "UNEXPECTED_DUPLICATE_DECISION",
                    "A duplicate decision is only valid when a duplicate is found");
        }

        AppUser reviewer = workflowService.requireReviewer(reviewerEmail);
        if (existing != null && request.duplicateAction() == DuplicateAction.SKIP) {
            document.setUploadStatus(ImportStatus.REJECTED);
            profile.setRejectReason("duplicate, skipped");
            profile.setReviewedBy(reviewer);
            profile.setReviewedAt(LocalDateTime.now());
            ObjectNode skipValue = objectMapper.createObjectNode();
            skipValue.put("status", ImportStatus.REJECTED.name());
            skipValue.put("reason", "duplicate, skipped");
            writeAudit(document, reviewer, "DUPLICATE_SKIPPED", null, skipValue);
            return new ResumeApprovalResponse(profile.getId(), null, ImportStatus.REJECTED);
        }

        ObjectNode oldValue = existing == null
                ? null
                : resourceAuditValue(existing, resourceSkillRepository.findByResourceId(existing.getId()));
        Resource resource = existing == null ? new Resource() : existing;
        if (existing == null || request.duplicateAction() == DuplicateAction.REPLACE) {
            applyAllFields(resource, validated, document);
        } else {
            mergeEmptyFields(resource, validated, document);
        }
        try {
            resource = resourceRepository.saveAndFlush(resource);
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "RESOURCE_DUPLICATE",
                    "Employee ID or email was added by another request; reload and review the duplicate");
        }
        updateSkills(resource, validated.skills(), request.duplicateAction() == DuplicateAction.REPLACE);

        document.setUploadStatus(ImportStatus.APPROVED);
        profile.setResource(resource);
        profile.setReviewedBy(reviewer);
        profile.setReviewedAt(LocalDateTime.now());
        profile.setRejectReason(null);
        ObjectNode draftNode = (ObjectNode) profile.getExtractedData();
        draftNode.put("employeeId", validated.employeeId());
        ObjectNode confidence = profile.getConfidence() instanceof ObjectNode confidenceNode
                ? confidenceNode
                : objectMapper.createObjectNode();
        confidence.put("employeeId", "HIGH");
        profile.setConfidence(confidence);

        ObjectNode newValue = resourceAuditValue(
                resource,
                resourceSkillRepository.findByResourceId(resource.getId()));
        writeAudit(resource, reviewer, existing == null ? "CREATED_FROM_RESUME" : "RESUME_DUPLICATE_APPLIED",
                oldValue, newValue);
        return new ResumeApprovalResponse(profile.getId(), resource.getId(), ImportStatus.APPROVED);
    }

    @Transactional
    public ResumeApprovalResponse reject(
            Long importId,
            ResumeRejectRequest request,
            String reviewerEmail) {
        ImportProfile profile = workflowService.requireProfileForUpdate(importId);
        SourceDocument document = profile.getSourceDocument();
        ImportStatus status = document.getUploadStatus();
        if (status != ImportStatus.EXTRACTED
                && status != ImportStatus.NEEDS_OCR
                && status != ImportStatus.FAILED) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "INVALID_IMPORT_STATUS",
                    "Only extracted, OCR-needed or failed imports can be rejected");
        }

        AppUser reviewer = workflowService.requireReviewer(reviewerEmail);
        document.setUploadStatus(ImportStatus.REJECTED);
        profile.setRejectReason(request.reason());
        profile.setReviewedBy(reviewer);
        profile.setReviewedAt(LocalDateTime.now());
        ObjectNode newValue = objectMapper.createObjectNode();
        newValue.put("status", ImportStatus.REJECTED.name());
        newValue.put("rejectReason", request.reason());
        writeAudit(document, reviewer, "IMPORT_REJECTED", null, newValue);
        return new ResumeApprovalResponse(profile.getId(), null, ImportStatus.REJECTED);
    }

    private ValidatedDraft validateDraft(ResumeDraftData draft, String requestedEmployeeId) {
        String employeeId = requestedEmployeeId == null ? "" : requestedEmployeeId.trim();
        if (!StringUtils.hasText(employeeId)) {
            throw workflowError(HttpStatus.BAD_REQUEST, "EMPLOYEE_ID_REQUIRED", "Employee ID is required");
        }
        if (!StringUtils.hasText(draft.name()) || draft.name().trim().length() > 150) {
            throw workflowError(HttpStatus.BAD_REQUEST, "NAME_REQUIRED", "Name is required");
        }
        if (!StringUtils.hasText(draft.email())
                || draft.email().trim().length() > 255
                || !EMAIL_PATTERN.matcher(draft.email().trim()).matches()) {
            throw workflowError(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", "A valid email address is required");
        }
        if (draft.experienceYears() == null
                || draft.experienceYears().signum() < 0
                || draft.experienceYears().compareTo(new BigDecimal("999.99")) > 0) {
            throw workflowError(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EXPERIENCE",
                    "Experience must be zero or greater");
        }
        List<Skill> knownSkills = skillRepository.findAll();
        Map<String, Skill> skillsByName = new LinkedHashMap<>();
        for (Skill skill : knownSkills) {
            skillsByName.put(skill.getName().toLowerCase(java.util.Locale.ROOT), skill);
            if (skill.getAliases() != null) {
                for (String alias : skill.getAliases()) {
                    if (alias != null) {
                        skillsByName.put(alias.toLowerCase(java.util.Locale.ROOT), skill);
                    }
                }
            }
        }

        List<Skill> resolvedSkills = new ArrayList<>();
        if (draft.skills() == null) {
            throw workflowError(HttpStatus.BAD_REQUEST, "SKILLS_REQUIRED", "Skills must be supplied as a list");
        }
        for (String requestedSkill : draft.skills()) {
            if (requestedSkill == null) {
                throw workflowError(HttpStatus.BAD_REQUEST, "UNKNOWN_SKILL", "A skill value is empty");
            }
            Skill skill = skillsByName.get(requestedSkill.toLowerCase(java.util.Locale.ROOT));
            if (skill == null) {
                throw workflowError(
                        HttpStatus.BAD_REQUEST,
                        "UNKNOWN_SKILL",
                        "Unknown skill '" + requestedSkill + "'. Map it to a skill in the master list first.");
            }
            if (resolvedSkills.stream().noneMatch(existing -> existing.getId().equals(skill.getId()))) {
                resolvedSkills.add(skill);
            }
        }

        String phone = normalizePhone(draft.phone());
        if (phone != null && phone.length() > 20) {
            throw workflowError(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Phone must be 20 characters or fewer");
        }
        if (employeeId.length() > 50) {
            throw workflowError(HttpStatus.BAD_REQUEST, "INVALID_EMPLOYEE_ID", "Employee ID must be 50 characters or fewer");
        }
        String designation = trimToNull(draft.designation());
        if (designation != null && designation.length() > 100) {
            throw workflowError(HttpStatus.BAD_REQUEST, "INVALID_DESIGNATION", "Designation must be 100 characters or fewer");
        }
        return new ValidatedDraft(
                employeeId,
                draft.name().trim(),
                draft.email().trim().toLowerCase(java.util.Locale.ROOT),
                phone,
                designation,
                draft.experienceYears(),
                resolvedSkills);
    }

    private void applyAllFields(Resource resource, ValidatedDraft draft, SourceDocument sourceDocument) {
        resource.setEmployeeId(draft.employeeId());
        resource.setName(draft.name());
        resource.setEmail(draft.email());
        resource.setPhone(draft.phone());
        resource.setDesignation(draft.designation());
        resource.setTotalExperienceYears(draft.experienceYears());
        resource.setStatus(ResourceStatus.ACTIVE);
        resource.setSource(ResourceSource.PDF);
        resource.setSourceDocument(sourceDocument);
    }

    private void mergeEmptyFields(Resource resource, ValidatedDraft draft, SourceDocument sourceDocument) {
        if (!StringUtils.hasText(resource.getEmployeeId())) {
            resource.setEmployeeId(draft.employeeId());
        }
        if (!StringUtils.hasText(resource.getName())) {
            resource.setName(draft.name());
        }
        if (!StringUtils.hasText(resource.getEmail())) {
            resource.setEmail(draft.email());
        }
        if (!StringUtils.hasText(resource.getPhone())) {
            resource.setPhone(draft.phone());
        }
        if (!StringUtils.hasText(resource.getDesignation())) {
            resource.setDesignation(draft.designation());
        }
        if (resource.getTotalExperienceYears() == null) {
            resource.setTotalExperienceYears(draft.experienceYears());
        }
        resource.setSource(ResourceSource.PDF);
        resource.setSourceDocument(sourceDocument);
    }

    private void updateSkills(Resource resource, List<Skill> skills, boolean replace) {
        if (replace) {
            resourceSkillRepository.deleteByResourceId(resource.getId());
        }
        Set<Long> existingSkillIds = new java.util.HashSet<>();
        List<ResourceSkill> existingSkills = List.of();
        if (!replace) {
            existingSkills = resourceSkillRepository.findByResourceId(resource.getId());
            existingSkills.forEach(resourceSkill -> existingSkillIds.add(resourceSkill.getSkill().getId()));
        }
        boolean primaryAssigned = existingSkills.stream()
                .anyMatch(resourceSkill -> Boolean.TRUE.equals(resourceSkill.getIsPrimary()));
        if (!replace && !primaryAssigned && !existingSkills.isEmpty()) {
            existingSkills.get(0).setIsPrimary(true);
            primaryAssigned = true;
        }
        for (Skill skill : skills) {
            if (existingSkillIds.contains(skill.getId())) {
                continue;
            }
            ResourceSkill resourceSkill = new ResourceSkill();
            ResourceSkillId id = new ResourceSkillId();
            id.setResourceId(resource.getId());
            id.setSkillId(skill.getId());
            resourceSkill.setId(id);
            resourceSkill.setResource(resource);
            resourceSkill.setSkill(skill);
            resourceSkill.setProficiency(3);
            resourceSkill.setYears(BigDecimal.ZERO);
            resourceSkill.setIsPrimary(!primaryAssigned);
            primaryAssigned = true;
            resourceSkillRepository.save(resourceSkill);
        }
    }

    private ResumeDraftData toDraftData(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "DRAFT_NOT_READY",
                    "The extracted draft is not available for approval");
        }
        try {
            return objectMapper.treeToValue(node, ResumeDraftData.class);
        } catch (JsonProcessingException exception) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "INVALID_STORED_DRAFT",
                    "The extracted draft could not be read");
        }
    }

    private String normalizePhone(String phone) {
        if (!StringUtils.hasText(phone)) {
            return null;
        }
        String cleaned = phone.replaceAll("[^\\d+ ]", "")
                .replaceAll("(?<!^)\\+", "")
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned.isBlank() ? null : cleaned;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private void ensureStatus(SourceDocument document, ImportStatus expected) {
        if (document.getUploadStatus() != expected) {
            throw workflowError(
                    HttpStatus.CONFLICT,
                    "INVALID_IMPORT_STATUS",
                    "Only extracted imports can be approved");
        }
    }

    private ObjectNode resourceAuditValue(Resource resource, List<ResourceSkill> resourceSkills) {
        ObjectNode value = objectMapper.createObjectNode();
        value.put("employeeId", resource.getEmployeeId());
        value.put("name", resource.getName());
        value.put("email", resource.getEmail());
        value.put("phone", resource.getPhone());
        value.put("designation", resource.getDesignation());
        if (resource.getTotalExperienceYears() != null) {
            value.put("experienceYears", resource.getTotalExperienceYears());
        }
        ArrayNode skillNames = value.putArray("skills");
        resourceSkills.forEach(resourceSkill -> skillNames.add(resourceSkill.getSkill().getName()));
        return value;
    }

    private void writeAudit(
            Resource resource,
            AppUser reviewer,
            String action,
            ObjectNode oldValue,
            ObjectNode newValue) {
        AuditLog auditLog = new AuditLog();
        auditLog.setEntity("RESOURCE");
        auditLog.setEntityId(resource.getId());
        auditLog.setAction(action);
        auditLog.setChangedBy(reviewer);
        auditLog.setOldValue(oldValue);
        auditLog.setNewValue(newValue);
        auditLogRepository.save(auditLog);
    }

    private void writeAudit(
            SourceDocument document,
            AppUser reviewer,
            String action,
            ObjectNode newValue) {
        writeAudit(document, reviewer, action, null, newValue);
    }

    private void writeAudit(
            SourceDocument document,
            AppUser reviewer,
            String action,
            ObjectNode oldValue,
            ObjectNode newValue) {
        AuditLog auditLog = new AuditLog();
        auditLog.setEntity("SOURCE_DOCUMENT");
        auditLog.setEntityId(document.getId());
        auditLog.setAction(action);
        auditLog.setChangedBy(reviewer);
        auditLog.setOldValue(oldValue);
        auditLog.setNewValue(newValue);
        auditLogRepository.save(auditLog);
    }

    private ResumeUploadException workflowError(HttpStatus status, String code, String message) {
        return new ResumeUploadException(status, code, message);
    }

    private record ValidatedDraft(
            String employeeId,
            String name,
            String email,
            String phone,
            String designation,
            BigDecimal experienceYears,
            List<Skill> skills) {
    }
}
