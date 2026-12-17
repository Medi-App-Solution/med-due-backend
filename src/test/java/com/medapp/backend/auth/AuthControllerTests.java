package com.medapp.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.medapp.backend.auth.GoogleIdTokenVerifier.GoogleIdentity;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private RevokedTokenRepository revokedTokens;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GoogleIdTokenVerifier googleVerifier;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAll();
        revokedTokens.deleteAll();
    }

    @Test
    void registerReturnsTokenAndStoresHashedPassword() throws Exception {
        register("Alice@Example.com", "secret-password")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));

        User user = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertThat(user.getPasswort()).isNotEqualTo("secret-password").startsWith("{bcrypt}");
    }

    @Test
    void registerRejectsDuplicateEmail() throws Exception {
        register("bob@example.com", "secret-password").andExpect(status().isCreated());

        register("BOB@example.com", "other-password")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void registerRejectsInvalidInput() throws Exception {
        register("not-an-email", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void registerRejectsPasswordExceedingBcryptByteLimit() throws Exception {
        // 40 chars but 80 UTF-8 bytes
        register("erin@example.com", "ä".repeat(40))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("passwordWithinBcryptLimit: password must not exceed 72 bytes"));
    }

    @Test
    void protectedEndpointRejectsExpiredToken() throws Exception {
        Instant past = Instant.now().minus(Duration.ofHours(2));
        String token = sign(jwtEncoder, "med-due-backend", past, past.plus(Duration.ofHours(1)));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsTokenSignedWithOtherKey() throws Exception {
        SecretKey otherKey = new SecretKeySpec(
                "another-secret-that-is-at-least-32-bytes".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        Instant now = Instant.now();
        String token = sign(
                new NimbusJwtEncoder(new ImmutableSecret<>(otherKey)),
                "med-due-backend",
                now,
                now.plus(Duration.ofHours(1)));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsTokenWithWrongIssuer() throws Exception {
        Instant now = Instant.now();
        String token = sign(jwtEncoder, "someone-else", now, now.plus(Duration.ofHours(1)));

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    private static String sign(JwtEncoder encoder, String issuer, Instant issuedAt, Instant expiresAt) {
        return sign(encoder, issuer, UUID.randomUUID().toString(), issuedAt, expiresAt);
    }

    private static String sign(JwtEncoder encoder, String issuer, String id, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject("1")
                .claim(JwtService.EMAIL_CLAIM, "mallory@example.com");
        if (id != null) {
            claims.id(id);
        }
        return encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    @Test
    void loginReturnsTokenThatGrantsAccessToProtectedEndpoint() throws Exception {
        register("carol@example.com", "secret-password").andExpect(status().isCreated());

        String response = login("Carol@example.com", "secret-password")
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = JsonPath.read(response, "$.accessToken");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carol@example.com"))
                .andExpect(jsonPath("$.id").isNumber());
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        register("dave@example.com", "secret-password").andExpect(status().isCreated());

        login("dave@example.com", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void loginAcceptsUnprefixedBcryptHashFromSeedData() throws Exception {
        // Same hash as db/seed.sql for "demo-password"
        userRepository.save(
                new User(null, "demo@med-due.local", "$2y$12$LgTwhmfbM1Poj5VqYXVWQeAc1L0H6Lxh0hZMe2riOr8J3mYP.rDce"));

        login("demo@med-due.local", "demo-password").andExpect(status().isOk());
    }

    @Test
    void loginRejectsUnknownUser() throws Exception {
        login("nobody@example.com", "secret-password").andExpect(status().isUnauthorized());
    }

    @Test
    void googleSignInCreatesOneAccountAndReturnsAUsableToken() throws Exception {
        when(googleVerifier.verify("first-token")).thenReturn(new GoogleIdentity("123", "user@example.com"));
        when(googleVerifier.verify("next-token")).thenReturn(new GoogleIdentity("123", "changed@example.com"));

        google("first-token").andExpect(status().isOk());
        User user = userRepository.findByGoogleSubject("123").orElseThrow();
        assertThat(user.getPasswort()).isNull();

        String response = google("next-token")
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = JsonPath.read(response, "$.accessToken");
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId()))
                .andExpect(jsonPath("$.email").value("user@example.com"));
        assertThat(userRepository.count()).isEqualTo(1);
        login("user@example.com", "secret-password").andExpect(status().isUnauthorized());
    }

    @Test
    void googleSignInDoesNotLinkExistingPasswordAccountByEmail() throws Exception {
        register("existing@example.com", "secret-password").andExpect(status().isCreated());
        when(googleVerifier.verify("google-token")).thenReturn(new GoogleIdentity("123", "existing@example.com"));

        google("google-token").andExpect(status().isConflict());

        assertThat(userRepository.findByGoogleSubject("123")).isEmpty();
        login("existing@example.com", "secret-password").andExpect(status().isOk());
    }

    @Test
    void googleSignInRejectsInvalidToken() throws Exception {
        when(googleVerifier.verify("invalid-token"))
                .thenThrow(new InvalidCredentialsException("Invalid Google ID token"));

        google("invalid-token").andExpect(status().isUnauthorized());
        google("").andExpect(status().isBadRequest());
        assertThat(userRepository.count()).isZero();
    }

    @Test
    void protectedEndpointRequiresToken() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsInvalidToken() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsTokenWithoutId() throws Exception {
        Instant now = Instant.now();
        String withId = sign(jwtEncoder, "med-due-backend", now, now.plus(Duration.ofHours(1)));
        String withoutId = sign(jwtEncoder, "med-due-backend", null, now, now.plus(Duration.ofHours(1)));

        me(withId).andExpect(status().isOk());
        me(withoutId).andExpect(status().isUnauthorized());
        logout(withoutId).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesOnlyTheUsedToken() throws Exception {
        String registered = accessToken(register("frank@example.com", "secret-password"));
        String otherDevice = accessToken(login("frank@example.com", "secret-password"));
        String otherUser = accessToken(register("grace@example.com", "secret-password"));

        logout(registered).andExpect(status().isNoContent());

        me(registered).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/medications").header("Authorization", "Bearer " + registered))
                .andExpect(status().isUnauthorized());
        logout(registered).andExpect(status().isUnauthorized());
        me(otherDevice).andExpect(status().isOk());
        me(otherUser).andExpect(status().isOk());
        me(accessToken(login("frank@example.com", "secret-password"))).andExpect(status().isOk());
    }

    @Test
    void logoutRevokesTokenFromGoogleSignIn() throws Exception {
        when(googleVerifier.verify("google-token")).thenReturn(new GoogleIdentity("123", "user@example.com"));
        String token = accessToken(google("google-token"));

        logout(token).andExpect(status().isNoContent());

        me(token).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRequiresToken() throws Exception {
        mockMvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
        assertThat(revokedTokens.count()).isZero();
    }

    @Test
    void revokingTheSameTokenAgainIsHarmless() throws Exception {
        // Two concurrent logouts can both pass authentication before either one stores the revocation.
        Jwt jwt = jwtDecoder.decode(accessToken(register("heidi@example.com", "secret-password")));

        jwtService.revoke(jwt);
        jwtService.revoke(jwt);

        assertThat(revokedTokens.findAll()).extracting(RevokedToken::getJti).containsExactly(jwt.getId());
    }

    @Test
    void logoutDeletesRevokedTokensOnlyOnceTheDecoderRejectsThemAsExpired() throws Exception {
        Instant now = Instant.now();
        Instant issuedAt = now.minus(Duration.ofHours(1));
        // Expired, but still accepted because of the allowed clock skew.
        String withinSkew = sign(jwtEncoder, "med-due-backend", issuedAt, now.minusSeconds(30));
        logout(withinSkew).andExpect(status().isNoContent());
        jdbcTemplate.update(
                "INSERT INTO revoked_tokens (jti, expires_at) VALUES (?, ?)", "long-expired", now.minusSeconds(90));

        logout(accessToken(register("ivan@example.com", "secret-password"))).andExpect(status().isNoContent());

        assertThat(revokedTokens.existsById("long-expired")).isFalse();
        assertThat(revokedTokens.count()).isEqualTo(2);
        me(withinSkew).andExpect(status().isUnauthorized());
    }

    @Test
    void publicEndpointsAreAccessibleWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/info")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    private ResultActions me(String token) throws Exception {
        return mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token));
    }

    private ResultActions logout(String token) throws Exception {
        return mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token));
    }

    private static String accessToken(ResultActions response) throws Exception {
        return JsonPath.read(response.andReturn().getResponse().getContentAsString(), "$.accessToken");
    }

    private ResultActions register(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(
                post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(email, password)));
    }

    private ResultActions google(String idToken) throws Exception {
        return mockMvc.perform(
                post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content("""
                        {"idToken": "%s"}
                        """.formatted(idToken)));
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }
}
