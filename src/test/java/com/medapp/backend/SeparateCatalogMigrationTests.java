package com.medapp.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.OffsetDateTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs V5 on a database that already contains entries. */
@Testcontainers(disabledWithoutDocker = true)
class SeparateCatalogMigrationTests {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.6-alpine");

    @Test
    void keepsEntriesAndRemovesManualMedicationsFromTheCatalog() {
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("4").load().migrate();
        jdbc.execute("""
                INSERT INTO users (id, email, password_hash) VALUES (1, 'a@example.com', 'x');
                INSERT INTO medications (id, gtin, name)
                VALUES (1, '7680551380016', 'Dafalgan'), (2, NULL, 'Vitamin D'), (3, NULL, 'Unused');
                INSERT INTO medication_user (id, user_id, medication_id, disposal_date, comments, updated_at)
                VALUES (1, 1, 1, '2027-03-31', 'scanned', '2026-01-01T00:00:00Z'),
                       (2, 1, 2, '2027-06-30', NULL, '2026-01-01T00:00:00Z');
                INSERT INTO notifications (medication_user_id, scheduled_for) VALUES (2, '2027-06-30');
                """);

        Flyway.configure().dataSource(dataSource).load().migrate();

        assertThat(jdbc.queryForList("SELECT * FROM medication_user ORDER BY id"))
                .extracting(row -> row.get("name"), row -> row.get("medication_id"), row -> row.get("comments"))
                .containsExactly(tuple("Dafalgan", 1L, "scanned"), tuple("Vitamin D", null, null));
        assertThat(jdbc.queryForList("SELECT name FROM medications", String.class))
                .containsExactly("Dafalgan");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Long.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT max(updated_at) FROM medication_user", OffsetDateTime.class))
                .isEqualTo(OffsetDateTime.parse("2026-01-01T00:00:00Z"));

        jdbc.update("UPDATE medication_user SET comments = 'new' WHERE id = 1");
        assertThat(jdbc.queryForObject("SELECT max(updated_at) FROM medication_user", OffsetDateTime.class))
                .isAfter(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
    }
}
