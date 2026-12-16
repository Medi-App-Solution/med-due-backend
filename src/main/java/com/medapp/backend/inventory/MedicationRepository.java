package com.medapp.backend.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

interface MedicationRepository extends JpaRepository<Medication, Long> {}
