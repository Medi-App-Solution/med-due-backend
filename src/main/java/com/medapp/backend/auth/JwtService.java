package com.medapp.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class JwtService {

    static final String EMAIL_CLAIM = "email";

    /** Tolerance of the decoder: a token is still accepted for this long after it expired. */
    static final Duration CLOCK_SKEW = Duration.ofSeconds(60);

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;
    private final RevokedTokenRepository revokedTokens;

    JwtService(JwtEncoder jwtEncoder, JwtProperties properties, RevokedTokenRepository revokedTokens) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.revokedTokens = revokedTokens;
    }

    AuthResponse issueToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .issuedAt(now)
                .expiresAt(now.plus(properties.expiration()))
                .subject(String.valueOf(user.getId()))
                .claim(EMAIL_CLAIM, user.getEmail())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token =
                jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AuthResponse(token, "Bearer", properties.expiration().toSeconds());
    }

    /** Rejects this token from now on. Other tokens of the same user stay valid. */
    @Transactional
    void revoke(Jwt jwt) {
        revokedTokens.insertIfAbsent(jwt.getId(), jwt.getExpiresAt());
        // Keep rows until the decoder rejects the token as expired, otherwise it would become valid again.
        revokedTokens.deleteExpiredBefore(Instant.now().minus(CLOCK_SKEW));
    }
}
