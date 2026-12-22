package com.rat.tracker.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rat.tracker.dto.imports.ResumeUploadResponse;
import com.rat.tracker.entity.AppUser;
import com.rat.tracker.entity.AuditLog;
import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.repository.AppUserRepository;
import com.rat.tracker.repository.AuditLogRepository;
import com.rat.tracker.repository.ImportProfileRepository;
import com.rat.tracker.repository.SourceDocumentRepository;
import com.rat.tracker.storage.FileStorageService;

@Service
public class ResumeUploadService {

    private static final byte[] PDF_HEADER = {'%', 'P', 'D', 'F', '-'};
    private static final long BYTES_PER_MEGABYTE = 1024L * 1024L;

    private final FileStorageService fileStorageService;
    private final SourceDocumentRepository sourceDocumentRepository;
    private final ImportProfileRepository importProfileRepository;
    private final AppUserRepository appUserRepository;
    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final long maximumFileSizeBytes;

    public ResumeUploadService(
            FileStorageService fileStorageService,
            SourceDocumentRepository sourceDocumentRepository,
            ImportProfileRepository importProfileRepository,
            AppUserRepository appUserRepository,
            AuditLogRepository auditLogRepository,
            ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher,
            @Value("${app.imports.max-file-size-mb:10}") long maximumFileSizeMb) {
        if (maximumFileSizeMb <= 0) {
            throw new IllegalArgumentException("Resume upload size limit must be positive");
        }
        this.fileStorageService = fileStorageService;
        this.sourceDocumentRepository = sourceDocumentRepository;
        this.importProfileRepository = importProfileRepository;
        this.appUserRepository = appUserRepository;
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.maximumFileSizeBytes = Math.multiplyExact(maximumFileSizeMb, BYTES_PER_MEGABYTE);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ResumeUploadResponse> uploadResumes(List<MultipartFile> files, String uploaderEmail)
            throws IOException {
        if (files == null || files.isEmpty()) {
            throw badRequest("FILE_REQUIRED", "A resume PDF file is required");
        }

        List<byte[]> contents = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            contents.add(validateAndRead(file));
        }

        AppUser uploader = appUserRepository.findByEmailIgnoreCase(uploaderEmail)
                .orElseThrow(() -> new ResumeUploadException(
                        HttpStatus.UNAUTHORIZED,
                        "UPLOADER_NOT_FOUND",
                        "The authenticated uploader could not be found"));
        List<String> storedKeys = new ArrayList<>();

        try {
            List<ResumeUploadResponse> responses = new ArrayList<>(files.size());
            for (int index = 0; index < files.size(); index++) {
                MultipartFile file = files.get(index);
                byte[] content = contents.get(index);
                String fileHash = sha256(content);
                boolean duplicateWarning = sourceDocumentRepository.existsByFileHash(fileHash);
                String storageKey = fileStorageService.save(new ByteArrayInputStream(content));
                storedKeys.add(storageKey);

                SourceDocument sourceDocument = new SourceDocument();
                sourceDocument.setFileName(file.getOriginalFilename());
                sourceDocument.setDocumentType("RESUME");
                sourceDocument.setContentType(file.getContentType());
                sourceDocument.setFileSizeBytes((long) content.length);
                sourceDocument.setFileHash(fileHash);
                sourceDocument.setUploadedBy(uploader);
                sourceDocument.setUploadStatus(ImportStatus.UPLOADED);
                sourceDocument.setS3Key(storageKey);
                sourceDocument = sourceDocumentRepository.save(sourceDocument);

                ImportProfile importProfile = new ImportProfile();
                importProfile.setSourceDocument(sourceDocument);
                importProfile = importProfileRepository.save(importProfile);

                AuditLog uploadAudit = new AuditLog();
                uploadAudit.setEntity("SOURCE_DOCUMENT");
                uploadAudit.setEntityId(sourceDocument.getId());
                uploadAudit.setAction("IMPORT_UPLOADED");
                uploadAudit.setChangedBy(uploader);
                uploadAudit.setNewValue(objectMapper.createObjectNode()
                        .put("status", ImportStatus.UPLOADED.name())
                        .put("duplicateWarning", duplicateWarning));
                auditLogRepository.save(uploadAudit);

                responses.add(new ResumeUploadResponse(
                        sourceDocument.getId(),
                        importProfile.getId(),
                        sourceDocument.getUploadStatus(),
                        duplicateWarning));
                eventPublisher.publishEvent(new ResumeUploadedEvent(sourceDocument.getId()));
            }
            return List.copyOf(responses);
        } catch (IOException | RuntimeException exception) {
            deleteStoredFiles(storedKeys, exception);
            throw exception;
        }
    }

    private byte[] validateAndRead(MultipartFile file) throws IOException {
        if (file == null) {
            throw badRequest("FILE_REQUIRED", "A resume PDF file is required");
        }
        if (file.isEmpty()) {
            throw badRequest("EMPTY_FILE", "The uploaded file is empty");
        }
        if (file.getSize() > maximumFileSizeBytes) {
            throw new ResumeUploadException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "The uploaded file exceeds the maximum size of "
                            + maximumFileSizeBytes / BYTES_PER_MEGABYTE + " MB");
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ResumeUploadException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "INVALID_FILE_EXTENSION",
                    "Only files with a .pdf extension are accepted");
        }
        if (!"application/pdf".equalsIgnoreCase(file.getContentType())) {
            throw new ResumeUploadException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "INVALID_CONTENT_TYPE",
                    "The uploaded file must have content type application/pdf");
        }

        byte[] content = file.getBytes();
        if (!startsWithPdfHeader(content)) {
            throw badRequest("INVALID_PDF_HEADER", "The file does not have a valid PDF header");
        }
        validateReadablePdf(content);
        return content;
    }

    private boolean startsWithPdfHeader(byte[] content) {
        if (content.length < PDF_HEADER.length) {
            return false;
        }
        for (int index = 0; index < PDF_HEADER.length; index++) {
            if (content[index] != PDF_HEADER[index]) {
                return false;
            }
        }
        return true;
    }

    private void validateReadablePdf(byte[] content) throws IOException {
        try (PDDocument document = Loader.loadPDF(content)) {
            if (document.isEncrypted()) {
                throw badRequest("PASSWORD_PROTECTED_PDF", "Password-protected PDFs are not accepted");
            }
        } catch (InvalidPasswordException exception) {
            throw badRequest("PASSWORD_PROTECTED_PDF", "Password-protected PDFs are not accepted");
        } catch (IOException exception) {
            throw badRequest("INVALID_PDF", "The uploaded file is not a readable PDF");
        }
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available in this Java runtime", exception);
        }
    }

    private void deleteStoredFiles(List<String> storageKeys, Exception originalException) {
        for (String storageKey : storageKeys) {
            try {
                fileStorageService.delete(storageKey);
            } catch (IOException cleanupException) {
                originalException.addSuppressed(cleanupException);
            }
        }
    }

    private ResumeUploadException badRequest(String errorCode, String message) {
        return new ResumeUploadException(HttpStatus.BAD_REQUEST, errorCode, message);
    }
}
