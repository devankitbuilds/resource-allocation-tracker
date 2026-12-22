package com.rat.tracker.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.rat.tracker.entity.AppUser;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.UserRole;
import com.rat.tracker.repository.AppUserRepository;
import com.rat.tracker.repository.ImportProfileRepository;
import com.rat.tracker.repository.SourceDocumentRepository;
import com.rat.tracker.storage.FileStorageService;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResumeImportControllerTests {

    private static final String UPLOADER_EMAIL = "resume-admin@example.invalid";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SourceDocumentRepository sourceDocumentRepository;

    @Autowired
    private ImportProfileRepository importProfileRepository;

    @Autowired
    private FileStorageService fileStorageService;

    private final List<Long> uploadedSourceIds = new ArrayList<>();

    @BeforeEach
    void createUploader() {
        AppUser uploader = new AppUser();
        uploader.setEmail(UPLOADER_EMAIL);
        uploader.setPasswordHash("test-password-hash");
        uploader.setRole(UserRole.ADMIN);
        appUserRepository.saveAndFlush(uploader);
    }

    @AfterEach
    void removeStoredTestFiles() throws IOException {
        for (Long sourceId : uploadedSourceIds) {
            sourceDocumentRepository.findById(sourceId)
                    .map(SourceDocument::getS3Key)
                    .ifPresent(storageKey -> {
                        try {
                            fileStorageService.delete(storageKey);
                        } catch (IOException exception) {
                            throw new IllegalStateException("Could not clean up synthetic test PDF", exception);
                        }
                    });
        }
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void acceptsValidPdfAndReturnsOneItemList() throws Exception {
        long profilesBefore = importProfileRepository.count();
        MockMultipartFile pdf = uploadFile("resume.pdf", "application/pdf", validPdf());

        MvcResult result = mockMvc.perform(multipart("/imports/resumes").file(pdf))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("UPLOADED"))
                .andExpect(jsonPath("$[0].duplicateWarning").value(false))
                .andReturn();

        Long sourceId = sourceDocumentId(result);
        uploadedSourceIds.add(sourceId);
        SourceDocument sourceDocument = sourceDocumentRepository.findById(sourceId).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(64, sourceDocument.getFileHash().length());
        org.junit.jupiter.api.Assertions.assertEquals("RESUME", sourceDocument.getDocumentType());
        org.junit.jupiter.api.Assertions.assertEquals(profilesBefore + 1, importProfileRepository.count());
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void acceptsMultiplePdfsInOneRequest() throws Exception {
        long profilesBefore = importProfileRepository.count();
        MvcResult result = mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("first.pdf", "application/pdf", validPdf()))
                        .file(uploadFile("second.pdf", "application/pdf", validPdf())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].status").value("UPLOADED"))
                .andExpect(jsonPath("$[1].status").value("UPLOADED"))
                .andReturn();

        uploadedSourceIds.add(sourceDocumentId(result, 0));
        uploadedSourceIds.add(sourceDocumentId(result, 1));
        org.junit.jupiter.api.Assertions.assertEquals(profilesBefore + 2, importProfileRepository.count());
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void acceptsDuplicatePdfAndSetsWarningInsteadOfBlockingIt() throws Exception {
        byte[] content = validPdf();
        MvcResult first = mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("first.pdf", "application/pdf", content)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].duplicateWarning").value(false))
                .andReturn();
        uploadedSourceIds.add(sourceDocumentId(first));

        MvcResult second = mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("second.pdf", "application/pdf", content)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].duplicateWarning").value(true))
                .andReturn();
        uploadedSourceIds.add(sourceDocumentId(second));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsEmptyFileWithClearErrorBody() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("empty.pdf", "application/pdf", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("EMPTY_FILE"))
                .andExpect(jsonPath("$.message").value("The uploaded file is empty"));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsFileLargerThanTenMegabytes() throws Exception {
        byte[] oversized = new byte[10 * 1024 * 1024 + 1];

        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("large.pdf", "application/pdf", oversized)))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.errorCode").value("FILE_TOO_LARGE"));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsNonPdfExtension() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("resume.txt", "application/pdf", validPdf())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FILE_EXTENSION"));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsFileWithWrongContentType() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("resume.pdf", "text/plain", validPdf())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CONTENT_TYPE"));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsPdfExtensionOnNonPdfContent() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile(
                                "not-really-a-pdf.pdf",
                                "application/pdf",
                                "not a PDF".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PDF_HEADER"));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsPasswordProtectedPdf() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("locked.pdf", "application/pdf", passwordProtectedPdf())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("PASSWORD_PROTECTED_PDF"));
    }

    @Test
    @WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
    void rejectsMissingFileWithClearErrorBody() throws Exception {
        mockMvc.perform(multipart("/imports/resumes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("FILE_REQUIRED"));
    }

    @Test
    @WithMockUser(username = "viewer@example.invalid", roles = "VIEWER")
    void rejectsNonAdminUploader() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("resume.pdf", "application/pdf", validPdf())))
                .andExpect(status().isForbidden());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(multipart("/imports/resumes")
                        .file(uploadFile("resume.pdf", "application/pdf", validPdf())))
                .andExpect(status().isUnauthorized());
    }

    private MockMultipartFile uploadFile(String filename, String contentType, byte[] content) {
        return new MockMultipartFile("file", filename, contentType, content);
    }

    private Long sourceDocumentId(MvcResult result) throws Exception {
        return sourceDocumentId(result, 0);
    }

    private Long sourceDocumentId(MvcResult result, int itemIndex) throws Exception {
        Number sourceId = JsonPath.read(
                result.getResponse().getContentAsString(),
                "$[" + itemIndex + "].sourceDocumentId");
        return sourceId.longValue();
    }

    private byte[] validPdf() throws IOException {
        try (PDDocument document = new PDDocument();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.save(output);
            return output.toByteArray();
        }
    }

    private byte[] passwordProtectedPdf() throws IOException {
        try (PDDocument document = new PDDocument();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            StandardProtectionPolicy protection = new StandardProtectionPolicy(
                    "owner-password",
                    "user-password",
                    new AccessPermission());
            protection.setEncryptionKeyLength(128);
            document.protect(protection);
            document.save(output);
            return output.toByteArray();
        }
    }

    @Test
@WithMockUser(username = UPLOADER_EMAIL, roles = "ADMIN")
void rejectsCorruptedPdfWithValidHeader() throws Exception {
    byte[] corruptedPdf =
            "%PDF-1.7\nThis is not a valid PDF"
                    .getBytes(StandardCharsets.UTF_8);

    mockMvc.perform(multipart("/imports/resumes")
                    .file(uploadFile(
                            "corrupted.pdf",
                            "application/pdf",
                            corruptedPdf)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PDF"));
}
}
