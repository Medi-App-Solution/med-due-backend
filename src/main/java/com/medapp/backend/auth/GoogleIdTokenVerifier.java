package com.medapp.backend.auth;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Component
class GoogleIdTokenVerifier {

    private static final String GOOGLE_JWK_SET_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final List<String> GOOGLE_ISSUERS = List.of("https://accounts.google.com", "accounts.google.com");

    private final NimbusJwtDecoder decoder =
            NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWK_SET_URI).build();
    private final String clientId;

    GoogleIdTokenVerifier(@Value("${app.security.google.client-id}") String clientId) {
        this.clientId = clientId.trim();
    }

    GoogleIdentity verify(String idToken) {
        if (clientId.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured");
        }

        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (BadJwtException _) {
            throw invalidToken();
        } catch (JwtException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is unavailable", ex);
        }
        return verifiedIdentity(jwt, clientId);
    }

    static GoogleIdentity verifiedIdentity(Jwt jwt, String clientId) {
        if (!hasExpectedIssuerAndAudience(jwt, clientId) || jwt.getExpiresAt() == null) {
            throw invalidToken();
        }

        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString(JwtService.EMAIL_CLAIM);
        if (!StringUtils.hasText(subject)
                || subject.length() > 255
                || !StringUtils.hasText(email)
                || !Boolean.TRUE.equals(jwt.getClaims().get("email_verified"))) {
            throw invalidToken();
        }

        String normalizedEmail = AuthService.normalizeEmail(email);
        if (normalizedEmail.length() > 254) {
            throw invalidToken();
        }
        return new GoogleIdentity(subject, normalizedEmail);
    }

    private static boolean hasExpectedIssuerAndAudience(Jwt jwt, String clientId) {
        String issuer = jwt.getClaimAsString("iss");
        List<String> audience = jwt.getAudience();
        return issuer != null && GOOGLE_ISSUERS.contains(issuer) && audience != null && audience.contains(clientId);
    }

    private static InvalidCredentialsException invalidToken() {
        return new InvalidCredentialsException("Invalid Google ID token");
    }

    record GoogleIdentity(String subject, String email) {}
}
