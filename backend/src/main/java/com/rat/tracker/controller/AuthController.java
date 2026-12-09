package com.rat.tracker.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.rat.tracker.dto.ActivateInvitationRequest;
import com.rat.tracker.dto.ChangePasswordRequest;
import com.rat.tracker.dto.LoginRequest;
import com.rat.tracker.dto.LoginResponse;
import com.rat.tracker.dto.RefreshTokenRequest;
import com.rat.tracker.service.AccountInvitationService;
import com.rat.tracker.service.AuthService;
import com.rat.tracker.service.UserManagementService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserManagementService userManagementService;
    private final AccountInvitationService accountInvitationService;

    @PostMapping("/invitations/activate")
    public ResponseEntity<Void> activateInvitation(
            @Valid @RequestBody ActivateInvitationRequest request) {
        accountInvitationService.activate(request.getToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/change")
    @PreAuthorize("hasAuthority('PASSWORD_CHANGE_REQUIRED')")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication) {
        userManagementService.changeOwnPassword(authentication.getName(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }
}
