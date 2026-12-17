package com.medapp.backend.inventory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The shared medication catalog. Other modules can only read it. */
@Service
@EnableConfigurationProperties(CatalogProperties.class)
public class MedicationCatalog {

    private static final int BATCH_SIZE = 1000;

    private final MedicationRepository medications;
    private final JdbcTemplate jdbc;

    MedicationCatalog(MedicationRepository medications, JdbcTemplate jdbc) {
        this.medications = medications;
        this.jdbc = jdbc;
    }

    public Optional<String> findNameByGtin(String gtin) {
        return findByGtin(gtin).map(Medication::getName);
    }

    /** The catalog may store the same GTIN with 8, 12, 13 or 14 digits. */
    Optional<Medication> findByGtin(String gtin) {
        String gtin14 = toGtin14(gtin);
        List<String> storedForms = Stream.of(8, 12, 13, 14)
                .map(length -> 14 - length)
                .filter(padding -> gtin14.startsWith("0".repeat(padding)))
                .map(gtin14::substring)
                .toList();
        return medications.findFirstByGtinInOrderById(storedForms);
    }

    static String toGtin14(String gtin) {
        return "0".repeat(14 - gtin.length()) + gtin;
    }

    /**
     * Adds new medications and updates changed ones. Medications missing in the list stay, because users may still own
     * a pack that is no longer sold.
     *
     * @return number of new or changed medications
     */
    @Transactional
    int store(List<CatalogMedication> catalog) {
        Map<String, CatalogMedication> stored = new HashMap<>();
        jdbc.query("SELECT gtin, name, manufacturer FROM medications", row -> {
            stored.put(row.getString(1), new CatalogMedication(row.getString(1), row.getString(2), row.getString(3)));
        });
        List<CatalogMedication> added = catalog.stream()
                .filter(item -> !stored.containsKey(item.gtin()))
                .toList();
        List<CatalogMedication> changed = catalog.stream()
                .filter(item -> stored.containsKey(item.gtin()) && !item.equals(stored.get(item.gtin())))
                .toList();

        // Another instance may insert the same medications at the same time.
        write("INSERT INTO medications (name, manufacturer, gtin) VALUES (?, ?, ?) ON CONFLICT DO NOTHING", added);
        write("UPDATE medications SET name = ?, manufacturer = ? WHERE gtin = ?", changed);
        return added.size() + changed.size();
    }

    private void write(String sql, List<CatalogMedication> items) {
        jdbc.batchUpdate(sql, items, BATCH_SIZE, (statement, item) -> {
            statement.setString(1, item.name());
            statement.setString(2, item.manufacturer());
            statement.setString(3, item.gtin());
        });
    }
}
