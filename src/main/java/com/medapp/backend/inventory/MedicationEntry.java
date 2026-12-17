package com.medapp.backend.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A user's inventory entry (table {@code medication_user}). */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "medication_user",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "medication_user_unique_entry",
                        columnNames = {"user_id", "medication_id", "disposal_date"}))
class MedicationEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "medication_id", nullable = false)
    private Medication medication;

    @Column(name = "disposal_date", nullable = false)
    private LocalDate disposalDate;

    @Column(columnDefinition = "TEXT")
    private String comments;

    MedicationEntry(Long userId, Medication medication, LocalDate disposalDate, String comments) {
        this.userId = userId;
        this.medication = medication;
        this.disposalDate = disposalDate;
        this.comments = comments;
    }

    void update(Medication medication, LocalDate disposalDate, String comments) {
        this.medication = medication;
        this.disposalDate = disposalDate;
        this.comments = comments;
    }
}
