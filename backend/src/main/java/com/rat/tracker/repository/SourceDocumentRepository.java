
package com.rat.tracker.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.ImportStatus;

public interface SourceDocumentRepository
        extends JpaRepository<SourceDocument, Long> {

    boolean existsByFileHash(String fileHash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update SourceDocument document set document.uploadedBy = null "
            + "where document.uploadedBy.id = :userId")
    int clearUploaderReferences(@Param("userId") Long userId);

    // Find pending documents in upload order, with a caller-supplied limit.
    @Query("""
            select document.id
            from SourceDocument document
            where document.uploadStatus = :status
            order by document.uploadedAt asc
            """)
    List<Long> findDocumentIdsByUploadStatus(
            @Param("status") ImportStatus status,
            Pageable pageable);

    // Atomically claim a document only if it is still UPLOADED.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update SourceDocument document
            set document.uploadStatus = :newStatus,
                document.updatedAt = CURRENT_TIMESTAMP
            where document.id = :documentId
            and document.uploadStatus = :expectedStatus
            """)
    int claimDocumentForExtraction(
            @Param("documentId") Long documentId,
            @Param("expectedStatus") ImportStatus expectedStatus,
            @Param("newStatus") ImportStatus newStatus);
}
