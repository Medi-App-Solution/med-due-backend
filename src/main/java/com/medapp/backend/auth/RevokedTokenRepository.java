package com.medapp.backend.auth;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {

    /** Does nothing if the token is already revoked, so concurrent logouts with one token all succeed. */
    @Modifying
    @Query(
            value = "INSERT INTO revoked_tokens (jti, expires_at) VALUES (:jti, :expiresAt) ON CONFLICT DO NOTHING",
            nativeQuery = true)
    void insertIfAbsent(String jti, Instant expiresAt);

    @Modifying
    @Query("DELETE FROM RevokedToken token WHERE token.expiresAt < :cutoff")
    void deleteExpiredBefore(Instant cutoff);
}
