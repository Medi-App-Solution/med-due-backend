package com.medapp.backend.notification;

import java.net.URI;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Push settings.
 *
 * @param zone time zone of the cron expression and of "today"
 * @param catchUpDays how many past days a run still covers
 */
@ConfigurationProperties(prefix = "app.push")
record PushProperties(String cron, ZoneId zone, int catchUpDays, Fcm fcm) {

    private static final int MAX_CATCH_UP_DAYS = 14;

    PushProperties {
        if (catchUpDays < 0 || catchUpDays > MAX_CATCH_UP_DAYS) {
            throw new IllegalArgumentException(
                    "app.push.catch-up-days (env PUSH_CATCH_UP_DAYS) must be between 0 and " + MAX_CATCH_UP_DAYS);
        }
    }

    /**
     * FCM settings.
     *
     * @param projectId Firebase project; push is disabled when blank
     * @param credentialsFile service account key; Application Default Credentials are used when blank
     */
    record Fcm(String projectId, String credentialsFile, URI baseUrl, Duration connectTimeout, Duration readTimeout) {}
}
