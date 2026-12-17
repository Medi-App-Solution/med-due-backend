package com.medapp.backend.inventory;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** Read access to the shared medication catalog for other modules. */
@Service
public class MedicationCatalog {

    private final MedicationRepository medications;

    MedicationCatalog(MedicationRepository medications) {
        this.medications = medications;
    }

    /**
     * Finds a medication name. The catalog may store the same GTIN with 8, 12, 13 or 14 digits.
     *
     * @param gtin14 GTIN padded with leading zeros to 14 digits
     */
    public Optional<String> findNameByGtin(String gtin14) {
        List<String> storedForms = Stream.of(8, 12, 13, 14)
                .map(length -> 14 - length)
                .filter(padding -> gtin14.startsWith("0".repeat(padding)))
                .map(gtin14::substring)
                .toList();
        return medications.findFirstByGtinInOrderById(storedForms).map(Medication::getName);
    }
}
