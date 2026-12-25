package com.learning.supportagent.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.learning.supportagent.ticketing.TicketService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

/** Tests when a reply is sent. {@code EmailToTicketTests} checks its content. */
class TicketReplySenderTests {

    private static final InboxProperties INBOX = new InboxProperties(true, "imaps", "localhost", 993,
            "support@example.com", "secret", "INBOX", Duration.ofSeconds(30), 3);

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final TicketService tickets = mock(TicketService.class);
    private final TicketReplySender replies =
            new TicketReplySender(mailSender, INBOX, tickets, new ReplyProperties(true, 5, "Support Team"));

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

    /** Such an email should have been a follow-up, so something is unusual: stay silent. */
    @Test
    void doesNotReplyWhenSubjectHasTicketNumber() {
        replies.sendTicketCreated("TKT-1002",
                email("asha@example.com", "Re: [TKT-1001] ticket created", false));

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    /** Five replies in an hour are fine; the sixth is not sent. This stops any remaining loop. */
    @ParameterizedTest
    @CsvSource({"5, 1", "6, 0"})
    void limitsRepliesPerHour(long ticketsInLastHour, int expectedReplies) {
        when(tickets.countLastHour("asha@example.com")).thenReturn(ticketsInLastHour);

        replies.sendTicketCreated("TKT-1006", email("asha@example.com", "Error 502", false));

        verify(mailSender, times(expectedReplies)).send(any(MimeMessage.class));
    }

    /** Same subject as the email, one "Re:", and no way to add headers with a line break. */
    @Test
    void keepsSubjectOfConversation() throws Exception {
        assertThat(replyTo("Hey").getSubject()).isEqualTo("Re: Hey");
        assertThat(replyTo("RE: Hey").getSubject()).isEqualTo("RE: Hey");

        MimeMessage reply = replyTo("Hey\r\nBcc: victim@example.com");
        assertThat(reply.getSubject()).isEqualTo("Re: Hey Bcc: victim@example.com");
        assertThat(reply.getHeader("Bcc")).isNull();
    }

    private MimeMessage replyTo(String subject) {
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        replies.sendTicketCreated("TKT-1001", email("asha@example.com", subject, false));
        verify(mailSender, atLeastOnce()).send(sent.capture());
        return sent.getValue();
    }

    @Test
    void sendsNothingWhenTurnedOff() {
        new TicketReplySender(mailSender, INBOX, tickets, new ReplyProperties(false, 5, "Support Team"))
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
        return new IncomingEmail("<1@example.com>", sender, subject, "Down", automatic, List.of());
    }
}
