package com.medapp.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.medapp.backend.inventory.DisposalSchedule;
import com.medapp.backend.notification.Notification.Status;
import com.medapp.backend.notification.PushSender.Message;
import com.medapp.backend.notification.PushSender.Result;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Runs on H2 here and on PostgreSQL in {@link DisposalReminderJobPostgresTests}. */
@SpringBootTest
@ActiveProfiles("test")
class DisposalReminderJobTests {

    /** 23:30 UTC on 1 January is already 2 January in Zurich. */
    static final Instant NOW = Instant.parse("2027-01-01T23:30:00Z");

    static final LocalDate TODAY = LocalDate.of(2027, 1, 2);

    @Autowired
    DisposalSchedule schedule;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    DeviceTokenRepository devices;

    @Autowired
    JdbcClient jdbc;

    final FakeSender sender = new FakeSender();

    /** Records what was sent. Delivers unless another result or an action is set for the device token. */
    static class FakeSender implements PushSender {

        final List<String> sentTo = new CopyOnWriteArrayList<>();
        final List<Message> messages = new CopyOnWriteArrayList<>();
        final Map<String, Result> results = new ConcurrentHashMap<>();
        Runnable beforeSend = () -> {};
        boolean enabled = true;

        @Override
        public boolean isEnabled() {
            return enabled;
        }

        @Override
        public Result send(String deviceToken, Message message) {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                    .isFalse();
            sentTo.add(deviceToken);
            messages.add(message);
            beforeSend.run();
            return results.getOrDefault(deviceToken, Result.DELIVERED);
        }
    }

    // All test classes share one H2 database, so leave nothing behind.
    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        for (String table : List.of("notifications", "device_tokens", "medication_user", "medications", "users")) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void remindsAllDevicesOfTheOwnerOnTheDisposalDateInTheConfiguredZone() {
        long user = user();
        long entry = entry(user, TODAY);
        entry(user, TODAY.plusDays(1));
        device(user, "phone");
        device(user, "tablet");
        device(user(), "device-of-someone-else");

        job(NOW).run();

        assertThat(sender.sentTo).containsExactlyInAnyOrder("phone", "tablet");
        assertThat(notifications.findAll()).singleElement().satisfies(notification -> {
            assertThat(notification.getEntryId()).isEqualTo(entry);
            assertThat(notification.getScheduledFor()).isEqualTo(TODAY);
            assertThat(notification.getStatus()).isEqualTo(Status.SENT);
            assertThat(notification.getSentAt()).isEqualTo(NOW);
            assertThat(notification.getClaimedAt()).isNull();
        });
        assertThat(devices.findByToken("phone").orElseThrow().getLastUsedAt()).isEqualTo(NOW);
    }

    @Test
    void messageHasTheEntryIdButNoMedicationName() {
        long user = user();
        long entry = entry(user, TODAY);
        device(user, "phone");

        job(NOW).run();

        assertThat(sender.messages).singleElement().satisfies(message -> {
            assertThat(message.data()).isEqualTo(Map.of("type", "DISPOSAL_REMINDER", "entryId", String.valueOf(entry)));
            assertThat(message.toString()).doesNotContain("Secretol");
        });
    }

    @Test
    void secondRunSendsNothing() {
        long user = user();
        entry(user, TODAY);
        device(user, "phone");

        job(NOW).run();
        job(NOW).run();
        job(NOW.plusSeconds(86_400)).run();

        assertThat(sender.sentTo).containsExactly("phone");
    }

    @Test
    void catchesUpOnMissedDaysWithinTheWindowOnly() {
        long user = user();
        device(user, "phone");
        long missed = entry(user, TODAY.minusDays(3));
        entry(user, TODAY.minusDays(4));

        job(NOW).run();

        assertThat(notifications.findAll())
                .singleElement()
                .extracting(Notification::getEntryId)
                .isEqualTo(missed);
        assertThat(sender.sentTo).hasSize(1);
    }

    @Test
    void failedReminderIsRetriedUntilTheWindowCloses() {
        long user = user();
        entry(user, TODAY);
        device(user, "phone");
        sender.results.put("phone", Result.FAILED);

        job(NOW).run();
        assertThat(onlyStatus()).isEqualTo(Status.FAILED);
        assertThat(notifications.findAll().getFirst().getSentAt()).isNull();

        sender.results.clear();
        job(NOW.plusSeconds(86_400)).run();
        assertThat(onlyStatus()).isEqualTo(Status.SENT);
        assertThat(sender.sentTo).hasSize(2);
    }

    @Test
    void failedReminderIsNotRetriedAfterTheWindow() {
        long user = user();
        entry(user, TODAY);
        device(user, "phone");
        sender.results.put("phone", Result.FAILED);

        job(NOW).run();
        job(NOW.plusSeconds(4 * 86_400)).run();

        assertThat(sender.sentTo).hasSize(1);
        assertThat(onlyStatus()).isEqualTo(Status.FAILED);
    }

    @Test
    void oneFailingDeviceOrUserDoesNotStopTheOthers() {
        long first = user();
        long second = user();
        entry(first, TODAY);
        entry(second, TODAY);
        device(first, "broken");
        device(first, "working");
        device(second, "other-user");
        sender.results.put("broken", Result.FAILED);

        job(NOW).run();

        assertThat(sender.sentTo).containsExactlyInAnyOrder("broken", "working", "other-user");
        assertThat(notifications.findAll()).extracting(Notification::getStatus).containsOnly(Status.SENT);
    }

    @Test
    void unexpectedSenderExceptionFailsOnlyThatReminder() {
        long first = user();
        long second = user();
        entry(first, TODAY);
        entry(second, TODAY);
        device(first, "a");
        device(second, "b");
        sender.beforeSend = () -> {
            if (sender.sentTo.size() == 1) {
                throw new IllegalStateException("boom");
            }
        };

        job(NOW).run();

        assertThat(notifications.findAll())
                .extracting(Notification::getStatus)
                .containsExactlyInAnyOrder(Status.FAILED, Status.SENT);
    }

    @Test
    void unregisteredTokensAreDeleted() {
        long user = user();
        entry(user, TODAY);
        device(user, "dead");
        device(user, "alive");
        sender.results.put("dead", Result.UNREGISTERED);

        job(NOW).run();

        assertThat(devices.findAll()).extracting(DeviceToken::getToken).containsExactly("alive");
        assertThat(onlyStatus()).isEqualTo(Status.SENT);
    }

    @Test
    void withoutDeviceTheReminderWaitsForOneAndIsCancelledAfterTheWindow() {
        long late = user();
        long never = user();
        entry(late, TODAY);
        entry(never, TODAY);

        job(NOW).run();
        assertThat(notifications.findAll()).extracting(Notification::getStatus).containsOnly(Status.PENDING);

        device(late, "new-phone");
        job(NOW.plusSeconds(86_400)).run();
        assertThat(sender.sentTo).containsExactly("new-phone");

        job(NOW.plusSeconds(4 * 86_400)).run();
        assertThat(notifications.findAll())
                .extracting(Notification::getStatus)
                .containsExactlyInAnyOrder(Status.SENT, Status.CANCELLED);
    }

    @Test
    void entryChangedOrDeletedBeforeTheRunIsNotReminded() {
        long user = user();
        device(user, "phone");
        long moved = entry(user, TODAY);
        long deleted = entry(user, TODAY);
        pending(moved, null);
        move(moved, TODAY.plusDays(30));
        jdbc.sql("DELETE FROM medication_user WHERE id = ?").param(deleted).update();

        job(NOW).run();

        assertThat(sender.sentTo).isEmpty();
    }

    @Test
    void entryChangedDuringTheRunIsCancelledAndRemindedWhenMovedBack() {
        long user = user();
        device(user, "phone");
        long first = entry(user, TODAY);
        long second = entry(user, TODAY);
        sender.beforeSend = () -> move(second, TODAY.plusDays(30));

        job(NOW).run();
        assertThat(sender.sentTo).hasSize(1);
        assertThat(status(first)).isEqualTo(Status.SENT);
        assertThat(status(second)).isEqualTo(Status.CANCELLED);

        sender.beforeSend = () -> {};
        move(second, TODAY);
        job(NOW).run();
        assertThat(sender.sentTo).hasSize(2);
        assertThat(status(second)).isEqualTo(Status.SENT);
    }

    @Test
    void reminderClaimedByARunningInstanceIsSkippedButOneOfACrashedInstanceIsSent() {
        long user = user();
        device(user, "phone");
        pending(entry(user, TODAY), NOW.minusSeconds(60));

        job(NOW).run();
        assertThat(sender.sentTo).isEmpty();

        job(NOW.plus(DisposalReminderJob.CLAIM_LEASE)).run();
        assertThat(sender.sentTo).containsExactly("phone");
        assertThat(onlyStatus()).isEqualTo(Status.SENT);
    }

    @Test
    void disabledPushRecordsNothing() {
        long user = user();
        entry(user, TODAY);
        device(user, "phone");
        sender.enabled = false;

        job(NOW).run();

        assertThat(sender.sentTo).isEmpty();
        assertThat(notifications.count()).isZero();
    }

    DisposalReminderJob job(Instant now) {
        PushProperties properties = new PushProperties("-", ZoneId.of("Europe/Zurich"), 3, null);
        return new DisposalReminderJob(
                schedule, notifications, devices, sender, properties, Clock.fixed(now, ZoneOffset.UTC));
    }

    long user() {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.sql("INSERT INTO users (email, password_hash) VALUES (?, 'hash')")
                .param(email)
                .update();
        return jdbc.sql("SELECT id FROM users WHERE email = ?")
                .param(email)
                .query(Long.class)
                .single();
    }

    long entry(long user, LocalDate disposalDate) {
        String name = "Secretol " + UUID.randomUUID();
        jdbc.sql("INSERT INTO medications (name) VALUES (?)").param(name).update();
        jdbc.sql("""
                        INSERT INTO medication_user (user_id, medication_id, disposal_date)
                        SELECT ?, id, ? FROM medications WHERE name = ?
                        """).params(user, disposalDate, name).update();
        return jdbc.sql("SELECT max(id) FROM medication_user").query(Long.class).single();
    }

    void device(long user, String token) {
        devices.insertIfAbsent(user, token, "ANDROID", NOW.minusSeconds(3600));
    }

    private void pending(long entry, Instant claimedAt) {
        notifications.insertIfAbsent(entry, Notification.DISPOSAL_REMINDER, TODAY, NOW);
        if (claimedAt != null) {
            Long id = notifications.findAll().getFirst().getId();
            assertThat(notifications.claim(id, claimedAt, claimedAt)).isEqualTo(1);
        }
    }

    private void move(long entry, LocalDate disposalDate) {
        jdbc.sql("UPDATE medication_user SET disposal_date = ? WHERE id = ?")
                .params(disposalDate, entry)
                .update();
    }

    private Status status(long entry) {
        return notifications
                .findByEntryIdAndTypeAndScheduledFor(entry, Notification.DISPOSAL_REMINDER, TODAY)
                .orElseThrow()
                .getStatus();
    }

    private Status onlyStatus() {
        assertThat(notifications.count()).isEqualTo(1);
        return notifications.findAll().getFirst().getStatus();
    }
}
