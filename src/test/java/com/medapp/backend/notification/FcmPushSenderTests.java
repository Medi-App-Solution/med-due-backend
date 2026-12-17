package com.medapp.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.jayway.jsonpath.JsonPath;
import com.medapp.backend.notification.PushSender.Message;
import com.medapp.backend.notification.PushSender.Result;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Uses a local fake of the Google token endpoint and of the FCM HTTP v1 API. */
@ExtendWith(OutputCaptureExtension.class)
class FcmPushSenderTests {

    private static final String DEVICE_TOKEN = "very-secret-device-token";
    private static final Message MESSAGE =
            new Message("MedDue", "Fällig, öffne die App", "disposal-7-2027-01-02", Map.of("entryId", "7"));

    @TempDir
    Path directory;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private HttpServer server;
    private URI baseUrl;

    private int tokenStatus = 200;
    private int fcmStatus = 200;
    private String fcmResponse = "{\"name\":\"projects/demo/messages/1\"}";
    private Duration fcmDelay = Duration.ZERO;
    private volatile String fcmRequest;
    private volatile String fcmPath;
    private volatile String fcmAuthorization;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(executor);
        server.createContext(
                "/token",
                exchange -> respond(
                        exchange,
                        tokenStatus,
                        "{\"access_token\":\"access\",\"token_type\":\"Bearer\",\"expires_in\":3600}"));
        server.createContext("/v1", exchange -> {
            fcmRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            fcmPath = exchange.getRequestURI().toString();
            fcmAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            sleep(fcmDelay);
            respond(exchange, fcmStatus, fcmResponse);
        });
        server.start();
        baseUrl = URI.create("http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    void sendsTheMessageWithAnAccessToken() throws Exception {
        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.DELIVERED);

        assertThat(fcmPath).isEqualTo("/v1/projects/demo/messages:send");
        assertThat(fcmAuthorization).isEqualTo("Bearer access");
        assertThat(read("$.message.token")).isEqualTo(DEVICE_TOKEN);
        assertThat(read("$.message.notification.title")).isEqualTo("MedDue");
        assertThat(read("$.message.notification.body")).isEqualTo("Fällig, öffne die App");
        assertThat(read("$.message.data.entryId")).isEqualTo("7");
        assertThat(read("$.message.android.notification.tag")).isEqualTo("disposal-7-2027-01-02");
    }

    @Test
    void reportsUnregisteredTokensWithoutLoggingThem(CapturedOutput output) throws Exception {
        fcmStatus = 404;
        fcmResponse = """
                {"error":{"code":404,"message":"Requested entity was not found.","status":"NOT_FOUND","details":[
                {"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"UNREGISTERED"}]}}
                """;

        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.UNREGISTERED);
        assertThat(output).contains("errorCode=UNREGISTERED").doesNotContain(DEVICE_TOKEN);
    }

    @Test
    void otherNotFoundResponsesDoNotCondemnTheToken() throws Exception {
        fcmStatus = 404;
        fcmResponse = "{\"error\":{\"code\":404,\"status\":\"NOT_FOUND\"}}";
        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.FAILED);

        fcmResponse = "<html>not found</html>";
        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.FAILED);
    }

    @Test
    void serverErrorFails() throws Exception {
        fcmStatus = 503;
        fcmResponse = "{\"error\":{\"code\":503,\"details\":[{\"errorCode\":\"UNAVAILABLE\"}]}}";

        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.FAILED);
    }

    @Test
    void timeoutFails(CapturedOutput output) throws Exception {
        fcmDelay = Duration.ofSeconds(5);
        long start = System.nanoTime();

        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.FAILED);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(4));
        assertThat(output).contains("FCM is not reachable").doesNotContain(DEVICE_TOKEN);
    }

    @Test
    void rejectedCredentialsFailWithoutCallingFcm() throws Exception {
        tokenStatus = 401;

        assertThat(sender().send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.FAILED);
        assertThat(fcmRequest).isNull();
    }

    @Test
    void isDisabledWithoutProjectOrReadableCredentials(CapturedOutput output) throws Exception {
        FcmPushSender noProject = sender("", "");
        FcmPushSender noFile = sender("demo", directory.resolve("missing.json").toString());
        Path invalid = Files.writeString(directory.resolve("invalid.json"), "{\"type\":\"service_account\"}");
        FcmPushSender invalidFile = sender("demo", invalid.toString());

        assertThat(noProject.isEnabled()).isFalse();
        assertThat(noFile.isEnabled()).isFalse();
        assertThat(invalidFile.isEnabled()).isFalse();
        assertThat(noProject.send(DEVICE_TOKEN, MESSAGE)).isEqualTo(Result.FAILED);
        assertThat(output).contains("Push notifications are disabled");
    }

    @ParameterizedTest
    @MethodSource("unusableCredentials")
    void unusableCredentialsFileDisablesPushWithoutLoggingItsContent(
            String description, String content, CapturedOutput output) throws Exception {
        Path file = directory.resolve("credentials.json");
        if (content != null) {
            Files.writeString(file, content);
        }

        assertThat(sender("demo", file.toString()).isEnabled()).isFalse();

        assertThat(output.getOut().lines().filter(line -> line.contains("ERROR")))
                .singleElement(InstanceOfAssertFactories.STRING)
                .contains("Push notifications are disabled");
        assertThat(output).doesNotContain("SECRET");
    }

    static Stream<Arguments> unusableCredentials() {
        String brokenKey = """
                {"type":"service_account","project_id":"demo","private_key_id":"SECRET-id","client_id":"1",
                "client_email":"SECRET@demo.iam.gserviceaccount.com","private_key":"%s"}
                """;
        return Stream.of(
                arguments("missing file", null),
                arguments("empty file", ""),
                arguments("truncated JSON", "{\"type\":"),
                arguments("array", "[]"),
                arguments("no fields", "{\"type\":\"service_account\"}"),
                arguments("unknown type", "{\"type\":\"SECRET\"}"),
                arguments("private_key is not PEM", brokenKey.formatted("SECRET")),
                arguments(
                        "private_key is not a key",
                        brokenKey.formatted(
                                "-----BEGIN PRIVATE KEY-----\\nSECRETSECRET\\n-----END PRIVATE KEY-----\\n")));
    }

    private FcmPushSender sender() throws Exception {
        return sender("demo", serviceAccountFile().toString());
    }

    private FcmPushSender sender(String projectId, String credentialsFile) {
        PushProperties.Fcm fcm = new PushProperties.Fcm(
                projectId, credentialsFile, baseUrl, Duration.ofSeconds(1), Duration.ofMillis(500));
        return new FcmPushSender(new PushProperties("-", null, 0, fcm));
    }

    /** A service account file with a throwaway key that points to the fake token endpoint. */
    private Path serviceAccountFile() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String key = Base64.getEncoder()
                .encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        return Files.writeString(directory.resolve("service-account.json"), """
                {"type":"service_account","project_id":"demo","private_key_id":"1","client_id":"1",
                "client_email":"push@demo.iam.gserviceaccount.com","token_uri":"%s/token",
                "private_key":"-----BEGIN PRIVATE KEY-----\\n%s\\n-----END PRIVATE KEY-----\\n"}
                """.formatted(baseUrl, key));
    }

    private String read(String path) {
        return JsonPath.read(fcmRequest, path);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }
}
