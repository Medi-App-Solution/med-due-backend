package com.medapp.backend.inventory;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface MedicationEntryRepository extends JpaRepository<MedicationEntry, Long> {

    @EntityGraph(attributePaths = "medication")
    Optional<MedicationEntry> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = "medication")
    List<MedicationEntry> findByUserId(Long userId, Sort sort);
}
