package com.medapp.backend.inventory;

import java.time.LocalDate;

/** {@code gtin} has 14 digits, or is {@code null} if the entry is not linked to the catalog. */
record MedicationEntryResponse(Long id, String name, LocalDate disposalDate, String comments, String gtin) {

    static MedicationEntryResponse from(MedicationEntry entry) {
        Medication medication = entry.getMedication();
        return new MedicationEntryResponse(
                entry.getId(),
                entry.getName(),
                entry.getDisposalDate(),
                entry.getComments(),
                medication == null ? null : MedicationCatalog.toGtin14(medication.getGtin()));
    }
}
