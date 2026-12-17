package com.medapp.backend.notification;

import com.medapp.backend.notification.Notification.Status;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** Every write is its own short transaction, so none is open while a push is sent. */
interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByEntryIdAndTypeAndScheduledFor(Long entryId, String type, LocalDate scheduledFor);

    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO notifications (medication_user_id, type, scheduled_for, status, created_at)
            VALUES (:entryId, :type, :scheduledFor, 'PENDING', :now)
            ON CONFLICT DO NOTHING
            """)
    int insertIfAbsent(Long entryId, String type, LocalDate scheduledFor, Instant now);

    /**
     * Reserves an unsent notification for the caller. Returns 1 for exactly one of several concurrent callers.
     * A CANCELLED one can be claimed too: the entry may have been moved back to its old date.
     */
    @Transactional
    @Modifying
    @Query("""
            update Notification n set n.claimedAt = :now
            where n.id = :id and n.status <> Status.SENT
                and (n.claimedAt is null or n.claimedAt < :expiredBefore)
            """)
    int claim(Long id, Instant now, Instant expiredBefore);

    /** Stores the result and releases the claim. Does nothing if another run has taken over an expired claim. */
    @Transactional
    @Modifying
    @Query("""
            update Notification n set n.status = :status, n.sentAt = :sentAt, n.claimedAt = null
            where n.id = :id and n.claimedAt = :claimedAt
            """)
    int complete(Long id, Instant claimedAt, Status status, Instant sentAt);

    @Transactional
    @Modifying
    @Query("""
            update Notification n set n.status = Status.CANCELLED
            where n.type = :type and n.status = Status.PENDING and n.scheduledFor < :date
            """)
    int cancelPendingBefore(String type, LocalDate date);
}
