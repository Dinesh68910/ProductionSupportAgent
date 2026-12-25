package com.learning.supportagent.ticketing.login;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.learning.supportagent.ticketing.login.AdminProperties.Admin;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Tests missing and bad settings. {@code LoginTests} covers the normal case. */
class AdminCreatorTests {

    private final AppUserRepository users = mock(AppUserRepository.class);

    /** No address, no password, a short password: no login is created, and the app keeps running. */
    @ParameterizedTest
    @CsvSource({"'', long-enough-password", "dinesh@example.com, ''", "dinesh@example.com, short"})
    void createsNoLoginFromBadSettings(String email, String password) {
        createAdmin(email, password);

        verify(users, never()).save(any());
    }

    /** BCrypt ignores or refuses everything after 72 bytes. */
    @Test
    void refusesTooLongPassword() {
        createAdmin("dinesh@example.com", "x".repeat(73));

        verify(users, never()).save(any());
    }

    private void createAdmin(String email, String password) {
        AdminProperties settings = new AdminProperties(List.of(new Admin("Dinesh", email, password)));
        new AdminCreator(settings, users, new BCryptPasswordEncoder()).run(null);
    }
}
