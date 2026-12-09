package com.rat.tracker.dto;

import com.rat.tracker.enums.UserRole;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InviteUserRequest {

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @NotNull
    private UserRole role;
}
