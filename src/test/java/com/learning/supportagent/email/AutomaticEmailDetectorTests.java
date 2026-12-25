package com.learning.supportagent.email;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Tests which emails count as automatic. */
class AutomaticEmailDetectorTests {

    /** Each of these headers alone is enough. */
    @ParameterizedTest
    @CsvSource({
            "Auto-Submitted, auto-replied",
            "Auto-Submitted, Auto-Generated",
            "Precedence, bulk",
            "List-Id, <news.example.com>",
            "List-Unsubscribe, <https://example.com/stop>",
            "X-Autoreply, yes",
            "Return-Path, <>",
            "Content-Type, multipart/report; boundary=x"
    })
    void recognizesHeaders(String name, String value) throws Exception {
        MimeMessage message = emptyMessage();
        message.setHeader(name, value);

        assertThat(AutomaticEmailDetector.isAutomatic(message, "asha@example.com")).isTrue();
    }

    /** Addresses that nobody reads. */
    @ParameterizedTest
    @ValueSource(strings = {"no-reply@example.com", "NoReply@example.com", "do_not_reply@example.com",
            "calendar-noreply@example.com", "mailer-daemon@example.com", "postmaster@example.com"})
    void recognizesProgramAddresses(String sender) throws Exception {
        assertThat(AutomaticEmailDetector.isAutomatic(emptyMessage(), sender)).isTrue();
    }

    /** A person's email must still get a reply, also when "no-reply" is only in the domain. */
    @ParameterizedTest
    @ValueSource(strings = {"asha@example.com", "asha.reply@example.com", "asha@no-reply.example.com"})
    void acceptsPeople(String sender) throws Exception {
        assertThat(AutomaticEmailDetector.isAutomatic(emptyMessage(), sender)).isFalse();
    }

    /** "Auto-Submitted: no" means that a person sent it. */
    @Test
    void acceptsAutoSubmittedNo() throws Exception {
        MimeMessage message = emptyMessage();
        message.setHeader("Auto-Submitted", "no");

        assertThat(AutomaticEmailDetector.isAutomatic(message, "asha@example.com")).isFalse();
    }

    private static MimeMessage emptyMessage() {
        return new MimeMessage(Session.getInstance(new Properties()));
    }
}
