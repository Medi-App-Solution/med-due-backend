package com.medapp.backend.medication;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MedicationService {

    private final MedicationRepository medicationRepository;
    private final MedicationEntryRepository medicationEntryRepository;

    MedicationService(MedicationRepository medicationRepository, MedicationEntryRepository medicationEntryRepository) {
        this.medicationRepository = medicationRepository;
        this.medicationEntryRepository = medicationEntryRepository;
    }

    @Transactional
    MedicationEntryResponse create(Long userId, CreateMedicationRequest request) {
        Medication medication = medicationRepository.save(new Medication(request.name()));
        MedicationEntry entry = medicationEntryRepository.save(new MedicationEntry(
                userId, medication, request.disposalDate(), request.comments()));
        return new MedicationEntryResponse(
                entry.getId(), medication.getName(), entry.getDisposalDate(), entry.getComments());
    }
}
