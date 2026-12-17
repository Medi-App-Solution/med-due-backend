package com.medapp.backend.inventory;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API of the inventory module: which entries reach their disposal date. */
@Service
public class DisposalSchedule {

    private final EntityManager entityManager;

    DisposalSchedule(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public record DueEntry(Long entryId, Long userId, LocalDate disposalDate) {}

    /** Entries of all users with a disposal date in the given range, both ends included. */
    @Transactional(readOnly = true)
    public List<DueEntry> findDue(LocalDate from, LocalDate to) {
        return entityManager
                .createQuery("""
                        select new com.medapp.backend.inventory.DisposalSchedule$DueEntry(e.id, e.userId, e.disposalDate)
                        from MedicationEntry e
                        where e.disposalDate between :from and :to
                        order by e.disposalDate, e.id
                        """, DueEntry.class)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();
    }

    /** Whether the entry still exists and still has this disposal date. */
    @Transactional(readOnly = true)
    public boolean isCurrent(DueEntry due) {
        MedicationEntry entry = entityManager.find(MedicationEntry.class, due.entryId());
        return entry != null && entry.getDisposalDate().equals(due.disposalDate());
    }
}
