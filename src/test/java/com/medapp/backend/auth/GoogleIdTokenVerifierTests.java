package com.medapp.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medapp.backend.auth.GoogleIdTokenVerifier.GoogleIdentity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;

class GoogleIdTokenVerifierTests {

    private static final String CLIENT_ID = "med-due.apps.googleusercontent.com";

    @ParameterizedTest
    @ValueSource(strings = {"accounts.google.com", "https://accounts.google.com"})
    void acceptsBothGoogleIssuers(String issuer) {
        assertThat(GoogleIdTokenVerifier.verifiedIdentity(
                        token().claim("iss", issuer).build(), CLIENT_ID))
                .isEqualTo(new GoogleIdentity("123", "user@example.com"));
    }

    @Test
    void rejectsUnexpectedIssuerOrAudienceAndUnverifiedEmail() {
        assertInvalid(token().issuer("https://example.com"));
        assertInvalid(token().audience(List.of("other.apps.googleusercontent.com")));
        assertInvalid(token().claim("email_verified", false));
        assertInvalid(token().subject(" "));
        assertInvalid(token().claims(claims -> claims.remove("exp")));
    }

    private static void assertInvalid(Jwt.Builder token) {
        assertThatThrownBy(() -> GoogleIdTokenVerifier.verifiedIdentity(token.build(), CLIENT_ID))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("google-token")
                .header("alg", "RS256")
                .issuer("https://accounts.google.com")
                .audience(List.of(CLIENT_ID))
                .subject("123")
                .claim("email", "User@Example.com")
                .claim("email_verified", true)
                .expiresAt(Instant.now().plusSeconds(300));
    }
}
