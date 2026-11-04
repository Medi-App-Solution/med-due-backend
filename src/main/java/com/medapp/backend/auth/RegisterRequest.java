package com.medapp.backend.auth;

import java.nio.charset.StandardCharsets;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72) String password) {

    static final int BCRYPT_MAX_BYTES = 72;

    // BCrypt rejects passwords longer than 72 bytes; multi-byte characters can exceed it within 72 chars.
    @AssertTrue(message = "password must not exceed " + BCRYPT_MAX_BYTES + " bytes")
    boolean isPasswordWithinBcryptLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }
}
