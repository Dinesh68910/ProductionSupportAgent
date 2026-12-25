package com.learning.supportagent.ticketing.login;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Saves and finds the people who can log in. */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    /** Finds a user by email address; upper and lower case do not matter. */
    Optional<AppUser> findByEmailIgnoreCase(String email);
}
