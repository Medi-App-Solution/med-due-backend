package com.medapp.backend.inventory;

import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface MedicationRepository extends JpaRepository<Medication, Long> {

    Optional<Medication> findFirstByGtinInOrderById(Collection<String> gtins);
}
