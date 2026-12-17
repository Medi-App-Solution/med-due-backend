package com.medapp.backend.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Can be shared by several users, so a single user's change must never modify it. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "medications")
class Medication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Set for catalog rows, {@code null} for manually entered medications. */
    @Column(length = 14, unique = true)
    private String gtin;

    @Column(nullable = false)
    private String name;

    private String manufacturer;

    Medication(String name) {
        this.name = name;
    }
}
