package com.medapp.backend.medication;

import org.springframework.data.jpa.repository.JpaRepository;

interface MedicationEntryRepository extends JpaRepository<MedicationEntry, Long> {}
