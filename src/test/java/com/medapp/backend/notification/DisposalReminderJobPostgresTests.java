package com.medapp.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Repeats the job tests on PostgreSQL with the real migrations and adds the concurrency cases. */
@Testcontainers(disabledWithoutDocker = true)
class DisposalReminderJobPostgresTests extends DisposalReminderJobTests {

    private static final int THREADS = 8;

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.url", postgres::getJdbcUrl);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    DeviceTokenService deviceTokens;

    @Test
    void concurrentRunsSendEachReminderOnce() throws Exception {
        for (int i = 0; i < 20; i++) {
            long user = user();
            entry(user, TODAY);
            device(user, "device-" + i);
        }

        inParallel(index -> {
            job(NOW.plusNanos(index * 1000L)).run();
            return null;
        });

        assertThat(sender.sentTo).hasSize(20).doesNotHaveDuplicates();
        assertThat(notifications.findAll())
                .hasSize(20)
                .extracting(Notification::getStatus)
                .containsOnly(Notification.Status.SENT);
    }

    @Test
    void concurrentRegistrationOfOneTokenKeepsOneRow() throws Exception {
        List<Long> users = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            users.add(user());
        }

        for (int round = 0; round < 20; round++) {
            DeviceTokenRequest request = new DeviceTokenRequest("token-" + round, "IOS");
            List<DeviceTokenResponse> responses = inParallel(index -> deviceTokens.register(users.get(index), request));
            assertThat(responses).hasSize(THREADS).containsOnly(responses.getFirst());
        }
        assertThat(devices.count()).isEqualTo(20);
    }

    private interface Task<T> {
        T run(int index) throws Exception;
    }

    private static <T> List<T> inParallel(Task<T> task) throws Exception {
        CyclicBarrier start = new CyclicBarrier(THREADS);
        try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                int index = i;
                Callable<T> callable = () -> {
                    start.await();
                    return task.run(index);
                };
                futures.add(executor.submit(callable));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
