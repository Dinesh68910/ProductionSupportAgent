package com.learning.supportagent.ticketing.login;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;

/** A person who can log in. Each object is one row of the {@code users} table. */
@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;
    private String name;
    private String passwordHash;
    private Instant createdAt;

    /** Only for JPA. */
    protected AppUser() {
    }

    /**
     * Creates a user. It is not saved yet.
     *
     * @param email        address used to log in; saved in lower case
     * @param name         name shown on the pages
     * @param passwordHash BCrypt hash, never the password itself
     */
    public AppUser(String email, String name, String passwordHash) {
        this.email = email.toLowerCase(Locale.ROOT);
        this.name = name;
        this.passwordHash = passwordHash;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
