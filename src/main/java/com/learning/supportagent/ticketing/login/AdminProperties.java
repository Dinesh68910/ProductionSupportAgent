package com.learning.supportagent.ticketing.login;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code admin} section of {@code application.yml}: the logins to create at startup.
 *
 * @param users the admins
 */
@ConfigurationProperties("admin")
public record AdminProperties(List<Admin> users) {

    /**
     * One admin.
     *
     * @param name     name shown on the pages
     * @param email    address used to log in, from an environment variable
     * @param password first password, from an environment variable; not needed once the login exists
     */
    public record Admin(String name, String email, String password) {

        /** Leaves the password out, because a record normally prints every field, also into logs. */
        @Override
        public String toString() {
            return "Admin[name=%s, email=%s, password=hidden]".formatted(name, email);
        }
    }
}
