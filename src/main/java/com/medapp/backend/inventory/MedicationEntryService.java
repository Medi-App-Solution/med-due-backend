package com.medapp.backend.inventory;

import com.medapp.backend.shared.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MedicationEntryService {

    private final MedicationEntryRepository entries;
    private final MedicationRepository medications;

    MedicationEntryService(MedicationEntryRepository entries, MedicationRepository medications) {
        this.entries = entries;
        this.medications = medications;
    }

    @Transactional(readOnly = true)
    List<MedicationEntryResponse> list(Long userId, Sort sort) {
        return entries.findByUserId(userId, sort).stream()
                .map(MedicationEntryResponse::from)
                .toList();
    }

    @Transactional
    MedicationEntryResponse create(Long userId, MedicationEntryRequest request) {
        Medication medication = medications.save(new Medication(request.name()));
        MedicationEntry entry =
                entries.save(new MedicationEntry(userId, medication, request.disposalDate(), request.comments()));
        return MedicationEntryResponse.from(entry);
    }

    @Transactional
    MedicationEntryResponse update(Long userId, Long id, MedicationEntryRequest request) {
        MedicationEntry entry = findOwned(userId, id);
        entry.update(request.name(), request.disposalDate(), request.comments());
        return MedicationEntryResponse.from(entry);
    }

    @Transactional
    void delete(Long userId, Long id) {
        entries.delete(findOwned(userId, id));
    }

    private MedicationEntry findOwned(Long userId, Long id) {
        return entries.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication entry " + id + " not found"));
    }
}
