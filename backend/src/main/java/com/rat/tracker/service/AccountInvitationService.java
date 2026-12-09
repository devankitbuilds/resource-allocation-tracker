package com.rat.tracker.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import com.rat.tracker.dto.AccountInvitationResponse;
import com.rat.tracker.dto.InviteUserRequest;
import com.rat.tracker.dto.TemporaryPasswordResponse;
import com.rat.tracker.notification.AccountEmailDeliveryException;
import com.rat.tracker.notification.AccountEmailSender;

@Service
public class AccountInvitationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AccountInvitationPersistenceService persistenceService;
    private final AccountEmailSender emailSender;
    private final PasswordEncoder passwordEncoder;
    private final String publicBaseUrl;
    private final String contextPath;
    private final Duration invitationLifetime;
    private final Duration resendWindow;
    private final int resendLimit;

    public AccountInvitationService(
            AccountInvitationPersistenceService persistenceService,
            AccountEmailSender emailSender,
            PasswordEncoder passwordEncoder,
            @Value("${app.accounts.public-base-url:}") String publicBaseUrl,
            @Value("${server.servlet.context-path:}") String contextPath,
            @Value("${app.accounts.invitation.expires-in:72h}") Duration invitationLifetime,
            @Value("${app.accounts.invitation.resend-window:24h}") Duration resendWindow,
            @Value("${app.accounts.invitation.resend-limit:3}") int resendLimit) {
        this.persistenceService = persistenceService;
        this.emailSender = emailSender;
        this.passwordEncoder = passwordEncoder;
        this.publicBaseUrl = publicBaseUrl;
        this.contextPath = contextPath;
        this.invitationLifetime = invitationLifetime;
        this.resendWindow = resendWindow;
        this.resendLimit = resendLimit;
        if (invitationLifetime.isZero() || invitationLifetime.isNegative()
                || resendWindow.isZero() || resendWindow.isNegative()
                || resendLimit < 1) {
            throw new IllegalArgumentException("Invitation expiry and resend settings must be positive");
        }
    }

    public AccountInvitationResponse invite(InviteUserRequest request, String actorEmail) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(invitationLifetime);
        String temporaryPassword = generateTemporaryPassword();
        String rawToken = generateSecret(32);
        String activationUrl = createActivationUrl(rawToken);
        AccountInvitationPersistenceService.InvitationRecord record =
                persistenceService.createPendingInvitation(
                        normalizeEmail(request.getEmail()),
                        request.getRole(),
                        passwordEncoder.encode(temporaryPassword),
                        hash(rawToken),
                        expiresAt,
                        actorEmail);
        return deliver(record, temporaryPassword, activationUrl);
    }

    public AccountInvitationResponse resend(Long userId, String actorEmail) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(invitationLifetime);
        String temporaryPassword = generateTemporaryPassword();
        String rawToken = generateSecret(32);
        String activationUrl = createActivationUrl(rawToken);
        AccountInvitationPersistenceService.InvitationRecord record =
                persistenceService.prepareResend(
                        userId,
                        passwordEncoder.encode(temporaryPassword),
                        hash(rawToken),
                        now,
                        expiresAt,
                        now.minus(resendWindow),
                        resendLimit,
                        actorEmail);
        return deliver(record, temporaryPassword, activationUrl);
    }

    public void activate(String rawToken) {
        persistenceService.activate(hash(rawToken), Instant.now());
    }

    public TemporaryPasswordResponse resetTemporaryPassword(Long userId, String actorEmail) {
        Instant expiresAt = Instant.now().plus(invitationLifetime);
        String temporaryPassword = generateTemporaryPassword();
        AccountInvitationPersistenceService.TemporaryPasswordResetRecord record =
                persistenceService.prepareTemporaryPasswordReset(
                        userId,
                        passwordEncoder.encode(temporaryPassword),
                        expiresAt,
                        actorEmail);
        try {
            emailSender.sendTemporaryPassword(
                    record.email(), record.role(), temporaryPassword, record.expiresAt());
            return new TemporaryPasswordResponse(
                    record.email(), "SENT", "Temporary password email sent.", record.expiresAt());
        } catch (AccountEmailDeliveryException exception) {
            return new TemporaryPasswordResponse(
                    record.email(),
                    "FAILED",
                    "Password was reset, but email delivery failed. Check mail settings and retry.",
                    record.expiresAt());
        }
    }

    private AccountInvitationResponse deliver(
            AccountInvitationPersistenceService.InvitationRecord record,
            String temporaryPassword,
            String activationUrl) {
        try {
            emailSender.sendInvitation(
                    record.email(),
                    record.role(),
                    temporaryPassword,
                    activationUrl,
                    record.expiresAt());
            return new AccountInvitationResponse(
                    record.userId(), record.email(), "SENT", "Invitation email sent.", record.expiresAt());
        } catch (AccountEmailDeliveryException exception) {
            return new AccountInvitationResponse(
                    record.userId(),
                    record.email(),
                    "FAILED",
                    "Invitation is stored, but email delivery failed. Check mail settings and retry.",
                    record.expiresAt());
        }
    }

    private String createActivationUrl(String rawToken) {
        if (publicBaseUrl.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "APP_ACCOUNTS_PUBLIC_BASE_URL is not configured");
        }
        URI baseUri;
        try {
            baseUri = URI.create(publicBaseUrl.trim());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "APP_ACCOUNTS_PUBLIC_BASE_URL is invalid");
        }
        if (!baseUri.isAbsolute()
                || baseUri.getHost() == null
                || baseUri.getUserInfo() != null
                || baseUri.getQuery() != null
                || baseUri.getFragment() != null
                || !("http".equalsIgnoreCase(baseUri.getScheme())
                        || "https".equalsIgnoreCase(baseUri.getScheme()))
                || ("http".equalsIgnoreCase(baseUri.getScheme()) && !isLoopback(baseUri.getHost()))) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "APP_ACCOUNTS_PUBLIC_BASE_URL must use HTTPS (HTTP is allowed only for localhost)");
        }
        String base = publicBaseUrl.trim().replaceAll("/+$", "");
        return UriComponentsBuilder.fromUriString(base)
                .path(contextPath)
                .path("/activate.html")
                .fragment("token=" + rawToken)
                .build()
                .encode()
                .toUriString();
    }

    private static boolean isLoopback(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host)
                || "[::1]".equals(host);
    }

    private static String generateSecret(int numberOfBytes) {
        byte[] bytes = new byte[numberOfBytes];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String generateTemporaryPassword() {
        char[] uppercase = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
        char[] lowercase = "abcdefghijklmnopqrstuvwxyz".toCharArray();
        char[] digits = "0123456789".toCharArray();
        char[] symbols = "!@#$%^&*()-_=+".toCharArray();
        char[][] requiredGroups = {uppercase, lowercase, digits, symbols};
        char[] password = new char[24];

        for (int i = 0; i < requiredGroups.length; i++) {
            password[i] = randomCharacter(requiredGroups[i]);
        }
        char[] allCharacters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*()-_=+"
                .toCharArray();
        for (int i = requiredGroups.length; i < password.length; i++) {
            password[i] = randomCharacter(allCharacters);
        }
        for (int i = password.length - 1; i > 0; i--) {
            int swapIndex = SECURE_RANDOM.nextInt(i + 1);
            char current = password[i];
            password[i] = password[swapIndex];
            password[swapIndex] = current;
        }
        return new String(password);
    }

    private static char randomCharacter(char[] characters) {
        return characters[SECURE_RANDOM.nextInt(characters.length)];
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for token hashing", exception);
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
