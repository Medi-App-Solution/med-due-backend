package com.medapp.backend.medication;

import org.springframework.data.jpa.repository.JpaRepository;

interface MedicationRepository extends JpaRepository<Medication, Long> {}
