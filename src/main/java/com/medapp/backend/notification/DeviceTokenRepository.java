package com.medapp.backend.notification;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    Optional<DeviceToken> findByToken(String token);

    /** The cap keeps the time for one reminder below the claim lease, see {@link DisposalReminderJob}. */
    List<DeviceToken> findTop20ByUserIdOrderByLastUsedAtDescIdDesc(Long userId);

    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO device_tokens (user_id, token, platform, created_at, last_used_at)
            VALUES (:userId, :token, :platform, :now, :now)
            ON CONFLICT DO NOTHING
            """)
    int insertIfAbsent(Long userId, String token, String platform, Instant now);

    @Transactional
    @Modifying
    @Query("""
            update DeviceToken d set d.userId = :userId, d.platform = :platform, d.lastUsedAt = :now
            where d.token = :token
            """)
    int assign(Long userId, String token, String platform, Instant now);

    @Transactional
    @Modifying
    @Query("delete from DeviceToken d where d.id = :id and d.userId = :userId")
    int deleteOwned(Long id, Long userId);

    @Transactional
    @Modifying
    @Query("update DeviceToken d set d.lastUsedAt = :now where d.id in :ids")
    void markUsed(Collection<Long> ids, Instant now);
}
