package com.medapp.backend.medication;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/medications")
class MedicationController {

    private final MedicationService medicationService;

    MedicationController(MedicationService medicationService) {
        this.medicationService = medicationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MedicationEntryResponse create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateMedicationRequest request) {
        return medicationService.create(Long.valueOf(Objects.requireNonNull(jwt.getSubject())), request);
    }
}
