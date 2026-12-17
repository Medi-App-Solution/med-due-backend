package com.medapp.backend.inventory;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface MedicationEntryRepository extends JpaRepository<MedicationEntry, Long> {

    /**
     * Locks the entry so that concurrent changes run one after the other. The medication is loaded separately: in a
     * joined query PostgreSQL would find no row if a concurrent rename replaced the medication.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MedicationEntry> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = "medication")
    List<MedicationEntry> findByUserId(Long userId, Sort sort);
}
