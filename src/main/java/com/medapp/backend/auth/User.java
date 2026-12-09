package com.medapp.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@NoArgsConstructor
@Getter
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash")
    private String passwort;

    @Column(name = "google_subject", unique = true)
    private String googleSubject;

    public User(Long id, String email, String passwort) {
        this.id = id;
        this.email = email;
        this.passwort = passwort;
    }

    static User fromGoogle(String email, String subject) {
        User user = new User(null, email, null);
        user.googleSubject = subject;
        return user;
    }
}
