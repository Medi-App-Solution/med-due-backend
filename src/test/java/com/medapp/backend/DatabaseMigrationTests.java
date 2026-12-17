package com.medapp.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class DatabaseMigrationTests {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.url", postgres::getJdbcUrl);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
        registry.add("app.catalog.enabled", () -> "false");
        registry.add("app.security.jwt.secret", () -> "test-secret-for-jwt-signing-at-least-32-bytes");
    }

    @Autowired
    Flyway flyway;

    @Autowired
    EntityManager entityManager;

    @Test
    void appliesMigrationsAndCreatesTables() {
        assertEquals("4", flyway.info().current().getVersion().getVersion());

        List<String> tables =
                List.of("users", "medications", "medication_user", "notifications", "device_tokens", "revoked_tokens");

        for (String table : tables) {
            assertTrue(tableExists(table), () -> "Missing table: " + table);
        }
    }

    @Test
    @Sql(scripts = "file:db/seed.sql")
    void loadsSeedData() {
        assertEquals(1, count("users"));
        assertEquals(3, count("medications"));
        assertEquals(3, count("medication_user"));
        assertEquals(3, count("notifications"));
        assertEquals(1, count("device_tokens"));
    }

    private boolean tableExists(String table) {
        Number count = (Number) entityManager
                .createNativeQuery("""
                        SELECT count(*)
                        FROM information_schema.tables
                        WHERE table_schema = 'public' AND table_name = :table
                        """)
                .setParameter("table", table)
                .getSingleResult();
        return count.longValue() == 1;
    }

    private long count(String table) {
        Number count = (Number)
                entityManager.createNativeQuery("SELECT count(*) FROM " + table).getSingleResult();
        return count.longValue();
    }
}
