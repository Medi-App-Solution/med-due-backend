package com.medapp.backend.inventory;

import java.time.LocalDate;

record MedicationEntryResponse(Long id, String name, LocalDate disposalDate, String comments) {

    static MedicationEntryResponse from(MedicationEntry entry) {
        return new MedicationEntryResponse(
                entry.getId(), entry.getMedication().getName(), entry.getDisposalDate(), entry.getComments());
    }
}
