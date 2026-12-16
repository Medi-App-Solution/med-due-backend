package com.medapp.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RegisterRequestTests {

    @Test
    void acceptsPasswordWith72AsciiBytes() {
        RegisterRequest request = new RegisterRequest("alice@example.com", "a".repeat(72));

        assertThat(request.isPasswordWithinBcryptLimit()).isTrue();
    }

    @Test
    void rejectsPasswordWith73AsciiBytes() {
        RegisterRequest request = new RegisterRequest("alice@example.com", "a".repeat(73));

        assertThat(request.isPasswordWithinBcryptLimit()).isFalse();
    }

    @Test
    void acceptsPasswordWith72Utf8Bytes() {
        RegisterRequest request = new RegisterRequest("alice@example.com", "ä".repeat(36));

        assertThat(request.isPasswordWithinBcryptLimit()).isTrue();
    }

    @Test
    void rejectsPasswordWith74Utf8Bytes() {
        RegisterRequest request = new RegisterRequest("alice@example.com", "ä".repeat(37));

        assertThat(request.isPasswordWithinBcryptLimit()).isFalse();
    }

    @Test
    void leavesNullPasswordForNotBlankValidation() {
        RegisterRequest request = new RegisterRequest("alice@example.com", null);

        assertThat(request.isPasswordWithinBcryptLimit()).isTrue();
    }
}
