package com.medapp.backend.inventory;

import com.medapp.backend.shared.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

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
        Medication previous = entry.getMedication();
        // Other entries may use the same medication, so a new name gets its own row.
        boolean renamed = !previous.getName().equals(request.name());
        Medication medication = renamed ? medications.save(new Medication(request.name())) : previous;
        entry.update(medication, request.disposalDate(), request.comments());
        try {
            entries.saveAndFlush(entry);
        } catch (DataIntegrityViolationException _) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Another entry for this medication already has this disposal date");
        }
        if (renamed) {
            medications.deleteIfUnused(previous.getId());
        }
        return MedicationEntryResponse.from(entry);
    }

    @Transactional
    void delete(Long userId, Long id) {
        MedicationEntry entry = findOwned(userId, id);
        entries.delete(entry);
        medications.deleteIfUnused(entry.getMedication().getId());
    }

    private MedicationEntry findOwned(Long userId, Long id) {
        return entries.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication entry " + id + " not found"));
    }
}
