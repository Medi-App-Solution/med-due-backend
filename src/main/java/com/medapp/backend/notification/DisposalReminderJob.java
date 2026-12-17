package com.medapp.backend.notification;

import com.medapp.backend.inventory.DisposalSchedule;
import com.medapp.backend.inventory.DisposalSchedule.DueEntry;
import com.medapp.backend.notification.Notification.Status;
import com.medapp.backend.notification.PushSender.Message;
import com.medapp.backend.notification.PushSender.Result;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reminds users of entries that reach their disposal date. Running it again, or on several instances at once, sends
 * nothing twice.
 */
@Component
class DisposalReminderJob {

    private static final Logger log = LoggerFactory.getLogger(DisposalReminderJob.class);

    /**
     * A claim older than this belongs to a crashed run. It must exceed the longest time for one entry: 20 devices with
     * a 40 s token request and a 15 s push request each.
     */
    static final Duration CLAIM_LEASE = Duration.ofMinutes(30);

    private final DisposalSchedule schedule;
    private final NotificationRepository notifications;
    private final DeviceTokenRepository devices;
    private final PushSender sender;
    private final PushProperties properties;
    private final Clock clock;

    DisposalReminderJob(
            DisposalSchedule schedule,
            NotificationRepository notifications,
            DeviceTokenRepository devices,
            PushSender sender,
            PushProperties properties,
            Clock clock) {
        this.schedule = schedule;
        this.notifications = notifications;
        this.devices = devices;
        this.sender = sender;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.push.cron}", zone = "${app.push.zone}")
    void run() {
        if (!sender.isEnabled()) {
            log.warn("Disposal reminders skipped: push notifications are disabled");
            return;
        }
        LocalDate today = LocalDate.now(clock.withZone(properties.zone()));
        LocalDate from = today.minusDays(properties.catchUpDays());
        notifications.cancelPendingBefore(Notification.DISPOSAL_REMINDER, from);

        List<DueEntry> due = schedule.findDue(from, today);
        log.info("Disposal reminders: {} entries due from {} to {}", due.size(), from, today);
        for (DueEntry entry : due) {
            try {
                remind(entry);
            } catch (RuntimeException ex) {
                log.error("Disposal reminder for entry {} failed", entry.entryId(), ex);
            }
        }
    }

    private void remind(DueEntry entry) {
        // The database stores microseconds; the claim is compared for equality later.
        Instant claimedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String type = Notification.DISPOSAL_REMINDER;
        notifications.insertIfAbsent(entry.entryId(), type, entry.disposalDate(), claimedAt);
        Long id = notifications
                .findByEntryIdAndTypeAndScheduledFor(entry.entryId(), type, entry.disposalDate())
                .map(Notification::getId)
                .orElse(null);
        if (id == null || notifications.claim(id, claimedAt, claimedAt.minus(CLAIM_LEASE)) == 0) {
            return; // entry deleted, already sent, or in progress elsewhere
        }
        // The entry may have changed since the list was loaded.
        Status status = schedule.isCurrent(entry) ? deliver(entry) : Status.CANCELLED;
        notifications.complete(id, claimedAt, status, status == Status.SENT ? clock.instant() : null);
    }

    /** SENT if any device got it, so that a retry never repeats it there. PENDING if the user has no device. */
    private Status deliver(DueEntry entry) {
        Message message = message(entry);
        List<Long> delivered = new ArrayList<>();
        List<Long> unregistered = new ArrayList<>();
        boolean failed = false;
        for (DeviceToken device : devices.findTop20ByUserIdOrderByLastUsedAtDescIdDesc(entry.userId())) {
            Result result = send(device, message);
            switch (result) {
                case DELIVERED -> delivered.add(device.getId());
                case UNREGISTERED -> unregistered.add(device.getId());
                default -> failed = true;
            }
        }
        updateDevices(delivered, unregistered);
        if (!delivered.isEmpty()) {
            return Status.SENT;
        }
        return failed ? Status.FAILED : Status.PENDING;
    }

    private Result send(DeviceToken device, Message message) {
        try {
            return sender.send(device.getToken(), message);
        } catch (RuntimeException ex) {
            log.error("Push to device {} failed", device.getId(), ex);
            return Result.FAILED;
        }
    }

    private void updateDevices(List<Long> delivered, List<Long> unregistered) {
        try {
            devices.markUsed(delivered, clock.instant());
            devices.deleteAllByIdInBatch(unregistered);
        } catch (RuntimeException ex) {
            // Must not hide a delivery, or the reminder would be sent again.
            log.error("Updating device tokens after a push failed", ex);
        }
    }

    /** Shown on lock screens and passed through Google, so it must not contain health data. */
    private static Message message(DueEntry entry) {
        return new Message(
                "MedDue",
                "Ein Eintrag in deiner Liste ist fällig. Öffne die App für Details.",
                "disposal-" + entry.entryId() + "-" + entry.disposalDate(),
                Map.of("type", Notification.DISPOSAL_REMINDER, "entryId", String.valueOf(entry.entryId())));
    }
}
