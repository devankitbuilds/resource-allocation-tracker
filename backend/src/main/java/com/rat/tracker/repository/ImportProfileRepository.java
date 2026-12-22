package com.rat.tracker.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.enums.ImportStatus;

import jakarta.persistence.LockModeType;

public interface ImportProfileRepository
        extends JpaRepository<ImportProfile, Long> {

    Optional<ImportProfile> findBySourceDocumentId(Long sourceDocumentId);

    Page<ImportProfile> findBySourceDocumentUploadStatus(
            ImportStatus status,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from ImportProfile profile "
            + "join fetch profile.sourceDocument where profile.id = :profileId")
    Optional<ImportProfile> findByIdForUpdate(@Param("profileId") Long profileId);
}
