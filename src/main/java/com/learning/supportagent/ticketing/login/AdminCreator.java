package com.learning.supportagent.ticketing.login;

import com.learning.supportagent.ticketing.login.AdminProperties.Admin;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the admin logins at startup, if they do not exist yet. */
@Component
public class AdminCreator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminCreator.class);

    private final AdminProperties settings;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AdminCreator(AdminProperties settings, AppUserRepository users,
                        PasswordEncoder passwordEncoder) {
        this.settings = settings;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Runs once after startup and handles each admin from the settings. */
    @Override
    public void run(ApplicationArguments args) {
        settings.users().forEach(this::createIfMissing);
    }

    /**
     * Creates one login. An existing login is left alone, so a restart never changes a password.
     * A missing setting is only logged: reading emails must work without the login pages.
     */
    private void createIfMissing(Admin admin) {
        if (admin.email().isBlank()) {
            log.warn("No login for {}: the email address is not set. Run scripts\\set-admin-logins.ps1",
                    admin.name());
            return;
        }
        if (users.findByEmailIgnoreCase(admin.email()).isPresent()) {
            return;
        }
        if (!isAcceptable(admin.password())) {
            log.warn("No login for {}: the password must have 12 to 72 characters. "
                    + "Run scripts\\set-admin-logins.ps1", admin.name());
            return;
        }
        users.save(new AppUser(admin.email(), admin.name(), passwordEncoder.encode(admin.password())));
        log.info("Login created for {}", admin.name());
    }

    /** At least 12 characters to be hard to guess, and at most the 72 bytes that BCrypt can use. */
    private static boolean isAcceptable(String password) {
        return password.length() >= 12
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
