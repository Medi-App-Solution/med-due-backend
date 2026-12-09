package com.medapp.backend.medication;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

record CreateMedicationRequest(
        @NotBlank @Size(max = 255) String name, @NotNull LocalDate disposalDate, String comments) {}
