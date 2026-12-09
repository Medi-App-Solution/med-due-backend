package com.medapp.backend.medication;

import java.time.LocalDate;

record MedicationEntryResponse(Long id, String name, LocalDate disposalDate, String comments) {}
