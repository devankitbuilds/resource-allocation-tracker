package com.rat.tracker.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rat.tracker.entity.AccountInvitation;

import jakarta.persistence.LockModeType;

public interface AccountInvitationRepository extends JpaRepository<AccountInvitation, Long> {

    Optional<AccountInvitation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from AccountInvitation invitation "
            + "join fetch invitation.user where invitation.tokenHash = :tokenHash")
    Optional<AccountInvitation> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccountInvitation> findFirstByUser_IdAndConsumedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(
            Long userId);

    long countByUser_IdAndResendTrueAndCreatedAtAfter(Long userId, Instant since);
}
