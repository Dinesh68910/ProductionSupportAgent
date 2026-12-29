package com.learning.supportagent.ticketing.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.learning.supportagent.TestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Tests the login with the real pages, the real security rules and a temporary database. */
@SpringBootTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password",
        "DB_PASSWORD=not-a-real-password",
        "admin.users[0].name=Dinesh",
        "admin.users[0].email=Dinesh@example.com",
        "admin.users[0].password=first-password",
        "admin.users[1].name=Roja",
        "admin.users[1].email=roja@example.com",
        "admin.users[1].password=second-password"
})
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class LoginTests {

    @Autowired
    private MockMvc browser;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private AdminCreator adminCreator;

    /** Without a login, every page leads to the login page, also one that does not exist. */
    @ParameterizedTest
    @CsvSource({"/", "/dashboard", "/tickets", "/something-new"})
    void sendsVisitorToLogin(String page) throws Exception {
        browser.perform(get(page))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void showsLoginPageAndStyles() throws Exception {
        browser.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        browser.perform(get("/css/app.css")).andExpect(status().isOk());
    }

    /** Both admins can log in. Upper and lower case do not matter in the address. */
    @ParameterizedTest
    @CsvSource({"dinesh@example.com, first-password", "ROJA@example.com, second-password"})
    void acceptsBothAdmins(String email, String password) throws Exception {
        browser.perform(formLogin().user(email).password(password))
                .andExpect(authenticated().withRoles("ADMIN"))
                .andExpect(redirectedUrl("/"));
    }

    /** A wrong password and an unknown address give the same answer, so nobody can find out addresses. */
    @ParameterizedTest
    @CsvSource({"dinesh@example.com, second-password", "stranger@example.com, first-password"})
    void refusesWrongLogin(String email, String password) throws Exception {
        browser.perform(formLogin().user(email).password(password))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    /** The start address leads to the dashboard, which shows who is logged in. */
    @Test
    void showsNameOnDashboard() throws Exception {
        browser.perform(get("/").with(user("roja@example.com").roles("ADMIN")))
                .andExpect(redirectedUrl("/dashboard"));
        browser.perform(get("/dashboard").with(user("roja@example.com").roles("ADMIN")))
                .andExpect(content().string(containsString("Roja")));
    }

    @Test
    void logsOut() throws Exception {
        browser.perform(logout()).andExpect(unauthenticated()).andExpect(redirectedUrl("/login?logout"));
    }

    /** A form without the hidden token, for example from another website, is refused. */
    @Test
    void refusesFormWithoutToken() throws Exception {
        browser.perform(post("/logout").with(user("roja@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    /** Only a BCrypt hash is stored, and a restart changes nothing. */
    @Test
    void storesOnlyHashAndKeepsItAfterRestart() {
        String hash = users.findByEmailIgnoreCase("dinesh@example.com").orElseThrow().getPasswordHash();
        assertThat(hash).startsWith("$2a$").doesNotContain("first-password");

        adminCreator.run(null); // what happens at the next start

        assertThat(users.count()).isEqualTo(2);
        assertThat(users.findByEmailIgnoreCase("dinesh@example.com").orElseThrow().getPasswordHash())
                .isEqualTo(hash);
    }
}
