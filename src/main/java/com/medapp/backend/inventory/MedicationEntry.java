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
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A user's inventory entry (table {@code medication_user}). */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "medication_user")
class MedicationEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** The catalog pack, or {@code null} if it is unknown. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "medication_id")
    private Medication medication;

    /** The name chosen by the user. It can differ from the name in the catalog. */
    @Column(nullable = false)
    private String name;

    @Column(name = "disposal_date", nullable = false)
    private LocalDate disposalDate;

    @Column(columnDefinition = "TEXT")
    private String comments;

    MedicationEntry(Long userId, Medication medication, String name, LocalDate disposalDate, String comments) {
        this.userId = userId;
        this.medication = medication;
        this.name = name;
        this.disposalDate = disposalDate;
        this.comments = comments;
    }

    void update(Medication medication, String name, LocalDate disposalDate, String comments) {
        this.medication = medication;
        this.name = name;
        this.disposalDate = disposalDate;
        this.comments = comments;
    }
}
