package com.learning.supportagent.email;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

/** Tests when a reply is sent. {@code EmailToTicketTests} checks its content. */
class TicketReplySenderTests {

    private static final InboxProperties INBOX = new InboxProperties(true, "imaps", "localhost", 993,
            "support@example.com", "secret", "INBOX", Duration.ofSeconds(30), 3);

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final TicketReplySender replies = new TicketReplySender(mailSender, INBOX, true);

    @BeforeEach
    void createEmptyMessages() {
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void repliesToPerson() {
        replies.sendTicketCreated("TKT-1001", email("asha@example.com", "Error 502", false));

        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void doesNotReplyToAutomaticEmail() {
        replies.sendTicketCreated("TKT-1001", email("asha@example.com", "Out of office", true));

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    /** Upper and lower case do not matter in an email address. */
    @Test
    void doesNotReplyToItself() {
        replies.sendTicketCreated("TKT-1001", email("Support@Example.com", "Error 502", false));

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    /** Stops a loop with a program that does not mark its answers as automatic. */
    @Test
    void doesNotReplyToAnswerOnOwnReply() {
        replies.sendTicketCreated("TKT-1002",
                email("asha@example.com", "Re: [TKT-1001] ticket created", false));

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendsNothingWhenTurnedOff() {
        new TicketReplySender(mailSender, INBOX, false)
                .sendTicketCreated("TKT-1001", email("asha@example.com", "Error 502", false));

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    /** A mail server problem or a broken address must not stop the agent. */
    @Test
    void doesNotPassErrorsOn() {
        doThrow(new MailSendException("server is down")).when(mailSender).send(any(MimeMessage.class));

        assertThatCode(() -> {
            replies.sendTicketCreated("TKT-1001", email("asha@example.com", "Error 502", false));
            replies.sendTicketCreated("TKT-1002", email("not an address", "Error 502", false));
        }).doesNotThrowAnyException();
    }

    private static IncomingEmail email(String sender, String subject, boolean automatic) {
        return new IncomingEmail("<1@example.com>", sender, subject, "Down", automatic);
    }
}
