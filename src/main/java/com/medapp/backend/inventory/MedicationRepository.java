package com.medapp.backend.inventory;

import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface MedicationRepository extends JpaRepository<Medication, Long> {

    /** Deletes a manually entered medication that no entry uses any more. Catalog rows always stay. */
    @Modifying(flushAutomatically = true)
    @Query("""
            delete from Medication m
            where m.id = :id
              and m.gtin is null
              and not exists (select 1 from MedicationEntry e where e.medication = m)
            """)
    void deleteIfUnused(Long id);

    Optional<Medication> findFirstByGtinInOrderById(Collection<String> gtins);
}
