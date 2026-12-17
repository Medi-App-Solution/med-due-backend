package com.medapp.backend.notification;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Sends through the FCM HTTP v1 API. Logs never contain device tokens. */
@Component
class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private final String projectId;
    private final GoogleCredentials credentials;
    private final RestClient client;

    FcmPushSender(PushProperties properties) {
        PushProperties.Fcm fcm = properties.fcm();
        this.projectId = fcm.projectId();
        this.credentials = loadCredentials(fcm);

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(fcm.connectTimeout()).build());
        requestFactory.setReadTimeout(fcm.readTimeout());
        this.client = RestClient.builder()
                .baseUrl(fcm.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public boolean isEnabled() {
        return credentials != null;
    }

    @Override
    public Result send(String deviceToken, Message message) {
        if (!isEnabled()) {
            return Result.FAILED;
        }
        try {
            credentials.refreshIfExpired();
            client.post()
                    .uri("/v1/projects/{projectId}/messages:send", projectId)
                    .headers(headers ->
                            headers.setBearerAuth(credentials.getAccessToken().getTokenValue()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", payload(deviceToken, message)))
                    .retrieve()
                    .toBodilessEntity();
            return Result.DELIVERED;
        } catch (RestClientResponseException ex) {
            String errorCode = errorCode(ex);
            log.warn("FCM rejected a push message: status={} errorCode={}", ex.getStatusCode(), errorCode);
            // A 404 without this code can mean a wrong project ID. Tokens must survive that.
            return "UNREGISTERED".equals(errorCode) ? Result.UNREGISTERED : Result.FAILED;
        } catch (IOException | RestClientException ex) {
            log.warn("FCM is not reachable: {}", ex.getMessage());
            return Result.FAILED;
        }
    }

    private static Map<String, Object> payload(String deviceToken, Message message) {
        return Map.of(
                "token", deviceToken,
                "notification", Map.of("title", message.title(), "body", message.body()),
                "data", message.data(),
                "android", Map.of("notification", Map.of("tag", message.tag())),
                "apns", Map.of("headers", Map.of("apns-collapse-id", message.tag())),
                "webpush", Map.of("notification", Map.of("tag", message.tag())));
    }

    private static String errorCode(RestClientResponseException ex) {
        try {
            ErrorBody body = ex.getResponseBodyAs(ErrorBody.class);
            if (body == null || body.error() == null || body.error().details() == null) {
                return null;
            }
            return body.error().details().stream()
                    .map(ErrorDetail::errorCode)
                    .filter(StringUtils::hasText)
                    .findFirst()
                    .orElse(null);
        } catch (RestClientException _) {
            return null; // not JSON, for example an error page of a proxy
        }
    }

    private static GoogleCredentials loadCredentials(PushProperties.Fcm fcm) {
        if (!StringUtils.hasText(fcm.projectId())) {
            log.warn("Push notifications are disabled: FCM_PROJECT_ID is not set");
            return null;
        }
        try {
            GoogleCredentials loaded = StringUtils.hasText(fcm.credentialsFile())
                    ? fromFile(Path.of(fcm.credentialsFile()))
                    : GoogleCredentials.getApplicationDefault();
            log.info("Push notifications are enabled for Firebase project {}", fcm.projectId());
            // The library would retry for minutes. The next device or run is the retry.
            return loaded.createScoped(SCOPE).createWithCustomRetryStrategy(false);
        } catch (IOException | RuntimeException ex) {
            // The library throws unchecked exceptions for malformed JSON, and its messages can quote the file.
            log.error(
                    "Push notifications are disabled: cannot load the FCM credentials from {} ({})",
                    StringUtils.hasText(fcm.credentialsFile())
                            ? "FCM_CREDENTIALS_FILE"
                            : "Application Default Credentials",
                    ex.getClass().getSimpleName());
            return null;
        }
    }

    private static GoogleCredentials fromFile(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return ServiceAccountCredentials.fromStream(in);
        }
    }

    private record ErrorBody(Error error) {}

    private record Error(List<ErrorDetail> details) {}

    private record ErrorDetail(String errorCode) {}
}
