package com.learning.supportagent.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.AuthenticationFailedException;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests the inbox connection against a fake mail server on this laptop. */
class InboxConnectionCheckTests {

    private static final String ADDRESS = "support@example.com";

    private final GreenMail server = new GreenMail(ServerSetupTest.SMTP_IMAP);

    /** Starts the fake server with one account before each test. */
    @BeforeEach
    void startServer() {
        server.start();
        server.setUser(ADDRESS, "secret");
    }

    @AfterEach
    void stopServer() {
        server.stop();
    }

    /** Two emails are sent, so two are counted. */
    @Test
    void countsMessages() throws Exception {
        GreenMailUtil.sendTextEmail(ADDRESS, "client@example.com", "Error 502", "Page down",
                server.getSmtp().getServerSetup());
        GreenMailUtil.sendTextEmail(ADDRESS, "client@example.com", "Login", "Cannot log in",
                server.getSmtp().getServerSetup());

        assertThat(check("secret").countMessages()).isEqualTo(2);
    }

    /** A wrong password gives a login error, not a wrong count. */
    @Test
    void refusesWrongPassword() {
        assertThatThrownBy(() -> check("wrong").countMessages())
                .isInstanceOf(AuthenticationFailedException.class);
    }

    /** The password must never appear when the settings are printed. */
    @Test
    void hidesPasswordWhenPrinted() {
        assertThat(settings("secret").toString()).doesNotContain("secret");
    }

    private InboxConnectionCheck check(String password) {
        return new InboxConnectionCheck(settings(password));
    }

    private InboxProperties settings(String password) {
        return new InboxProperties(true, "imap", "localhost", server.getImap().getPort(),
                ADDRESS, password, "INBOX", Duration.ofSeconds(30), 3);
    }
}
