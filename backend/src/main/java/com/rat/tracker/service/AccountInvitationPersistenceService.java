package com.rat.tracker.service;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rat.tracker.entity.AccountInvitation;
import com.rat.tracker.entity.AppUser;
import com.rat.tracker.entity.AuditLog;
import com.rat.tracker.enums.UserRole;
import com.rat.tracker.repository.AccountInvitationRepository;
import com.rat.tracker.repository.AppUserRepository;
import com.rat.tracker.repository.AuditLogRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AccountInvitationPersistenceService {

    private final AccountInvitationRepository invitationRepository;
    private final AppUserRepository appUserRepository;
    private final AuditLogRepository auditLogRepository;
    private final SessionService sessionService;

    @Transactional
    public InvitationRecord createPendingInvitation(
            String email,
            UserRole role,
            String passwordHash,
            String tokenHash,
            Instant expiresAt,
            String actorEmail) {
        AppUser actor = findAdmin(actorEmail);
        if (appUserRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw conflict("An account with this email already exists");
        }

        AppUser user = new AppUser();
        user.setEmail(normalizeEmail(email));
        user.setPasswordHash(passwordHash);
        user.setRole(role);
        user.setActive(false);
        user.setMustChangePassword(true);
        user.setTemporaryPasswordExpiresAt(expiresAt);
        AppUser savedUser;
        try {
            savedUser = appUserRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw conflict("An account with this email already exists");
        }

        AccountInvitation invitation = new AccountInvitation();
        invitation.setUser(savedUser);
        invitation.setCreatedBy(actor);
        invitation.setTokenHash(tokenHash);
        invitation.setExpiresAt(expiresAt);
        invitation.setResend(false);
        invitationRepository.saveAndFlush(invitation);

        recordAudit("INVITATION_CREATED", savedUser, actor, null, snapshot(savedUser));
        return new InvitationRecord(savedUser.getId(), savedUser.getEmail(), savedUser.getRole(), expiresAt);
    }

    @Transactional
    public InvitationRecord prepareResend(
            Long userId,
            String passwordHash,
            String tokenHash,
            Instant now,
            Instant expiresAt,
            Instant resendWindowStart,
            int resendLimit,
            String actorEmail) {
        AppUser user = appUserRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        AppUser actor = findAdmin(actorEmail);

        if (user.isActive() || !user.isMustChangePassword()) {
            throw pendingInvitationNotFound();
        }
        AccountInvitation activeInvitation = invitationRepository
                .findFirstByUser_IdAndConsumedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(userId)
                .orElseThrow(AccountInvitationPersistenceService::pendingInvitationNotFound);
        if (invitationRepository.countByUser_IdAndResendTrueAndCreatedAtAfter(userId, resendWindowStart)
                >= resendLimit) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS, "Invitation resend limit reached");
        }

        JsonNode oldValue = snapshot(user);
        activeInvitation.setRevokedAt(now);
        invitationRepository.saveAndFlush(activeInvitation);

        user.setPasswordHash(passwordHash);
        user.setTemporaryPasswordExpiresAt(expiresAt);
        AppUser savedUser = appUserRepository.saveAndFlush(user);

        AccountInvitation invitation = new AccountInvitation();
        invitation.setUser(savedUser);
        invitation.setCreatedBy(actor);
        invitation.setTokenHash(tokenHash);
        invitation.setExpiresAt(expiresAt);
        invitation.setResend(true);
        invitationRepository.saveAndFlush(invitation);

        recordAudit("INVITATION_RESENT", savedUser, actor, oldValue, snapshot(savedUser));
        return new InvitationRecord(savedUser.getId(), savedUser.getEmail(), savedUser.getRole(), expiresAt);
    }

    @Transactional
    public void activate(String tokenHash, Instant now) {
        AccountInvitation candidate = invitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(AccountInvitationPersistenceService::invalidInvitation);
        AppUser user = appUserRepository.findByIdForUpdate(candidate.getUser().getId())
                .orElseThrow(AccountInvitationPersistenceService::invalidInvitation);
        AccountInvitation invitation = invitationRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(AccountInvitationPersistenceService::invalidInvitation);

        if (invitation.getConsumedAt() != null
                || invitation.getRevokedAt() != null
                || !invitation.getExpiresAt().isAfter(now)
                || user.isActive()
                || !user.isMustChangePassword()) {
            throw invalidInvitation();
        }

        JsonNode oldValue = snapshot(user);
        invitation.setConsumedAt(now);
        invitationRepository.saveAndFlush(invitation);
        user.setActive(true);
        AppUser savedUser = appUserRepository.saveAndFlush(user);
        recordAudit("INVITATION_ACCEPTED", savedUser, savedUser, oldValue, snapshot(savedUser));
    }

    @Transactional
    public TemporaryPasswordResetRecord prepareTemporaryPasswordReset(
            Long userId,
            String passwordHash,
            Instant expiresAt,
            String actorEmail) {
        AppUser actor = findAdmin(actorEmail);
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        JsonNode oldValue = snapshot(user);
        user.setPasswordHash(passwordHash);
        user.setMustChangePassword(true);
        user.setTemporaryPasswordExpiresAt(expiresAt);
        AppUser savedUser = appUserRepository.saveAndFlush(user);
        sessionService.revokeAllSessionsForUser(userId);
        recordAudit("TEMPORARY_PASSWORD_RESET", savedUser, actor, oldValue, snapshot(savedUser));
        return new TemporaryPasswordResetRecord(
                savedUser.getEmail(), savedUser.getRole(), expiresAt);
    }

    private AppUser findAdmin(String email) {
        Optional<AppUser> actor = appUserRepository.findByEmailIgnoreCase(email);
        if (actor.isEmpty() || !actor.get().isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authenticated user no longer exists");
        }
        if (actor.get().getRole() != UserRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required");
        }
        return actor.get();
    }

    private void recordAudit(
            String action,
            AppUser subject,
            AppUser actor,
            JsonNode oldValue,
            JsonNode newValue) {
        AuditLog log = new AuditLog();
        log.setEntity("APP_USER");
        log.setEntityId(subject.getId());
        log.setAction(action);
        log.setChangedBy(actor);
        log.setOldValue(oldValue);
        log.setNewValue(newValue);
        auditLogRepository.save(log);
    }

    private JsonNode snapshot(AppUser user) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        node.put("id", user.getId());
        node.put("email", user.getEmail());
        node.put("role", user.getRole().name());
        node.put("active", user.isActive());
        node.put("mustChangePassword", user.isMustChangePassword());
        return node;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException pendingInvitationNotFound() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "No pending invitation exists for this account");
    }

    private static ResponseStatusException invalidInvitation() {
        return new ResponseStatusException(HttpStatus.GONE, "Invitation is invalid, expired, or already used");
    }

    record InvitationRecord(Long userId, String email, UserRole role, Instant expiresAt) {
    }

    record TemporaryPasswordResetRecord(String email, UserRole role, Instant expiresAt) {
    }
}
