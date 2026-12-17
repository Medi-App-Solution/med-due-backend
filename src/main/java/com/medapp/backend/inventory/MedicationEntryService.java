package com.medapp.backend.inventory;

import com.medapp.backend.shared.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MedicationEntryService {

    private final MedicationEntryRepository entries;
    private final MedicationCatalog catalog;

    MedicationEntryService(MedicationEntryRepository entries, MedicationCatalog catalog) {
        this.entries = entries;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    List<MedicationEntryResponse> list(Long userId, Sort sort) {
        return entries.findByUserId(userId, sort).stream()
                .map(MedicationEntryResponse::from)
                .toList();
    }

    @Transactional
    MedicationEntryResponse create(Long userId, MedicationEntryRequest request) {
        MedicationEntry entry = new MedicationEntry(
                userId, findInCatalog(request.gtin()), request.name(), request.disposalDate(), request.comments());
        return MedicationEntryResponse.from(entries.save(entry));
    }

    @Transactional
    MedicationEntryResponse update(Long userId, Long id, MedicationEntryRequest request) {
        MedicationEntry entry = findOwned(userId, id);
        // Without a GTIN the link stays, so that clients that do not know the field keep it.
        Medication medication = request.gtin() == null ? entry.getMedication() : findInCatalog(request.gtin());
        entry.update(medication, request.name(), request.disposalDate(), request.comments());
        return MedicationEntryResponse.from(entry);
    }

    @Transactional
    void delete(Long userId, Long id) {
        MedicationEntry entry = findOwned(userId, id);
        entries.delete(entry);
    }

    /** An unknown GTIN is no error: the barcode lookup also returns GTINs that are not in the catalog. */
    private Medication findInCatalog(String gtin) {
        return gtin == null ? null : catalog.findByGtin(gtin).orElse(null);
    }

    private MedicationEntry findOwned(Long userId, Long id) {
        return entries.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Medication entry " + id + " not found"));
    }
}
