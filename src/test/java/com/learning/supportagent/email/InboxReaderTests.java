package com.learning.supportagent.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.learning.supportagent.ticketing.TicketService;
import jakarta.mail.Flags;
import jakarta.mail.Message;
import jakarta.mail.Part;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.config.EnableIntegration;
import org.springframework.integration.mail.inbound.ImapMailReceiver;

/** Tests reading emails, using the fake mail server and the real receiver settings. */
class InboxReaderTests {

    private static final String ADDRESS = "support@example.com";

    private final GreenMail server = new GreenMail(ServerSetupTest.SMTP_IMAP);
    /** A stand-in for the database: no email has a ticket, unless a test says so. */
    private final TicketService tickets = mock(TicketService.class);
    private AnnotationConfigApplicationContext spring;
    private InboxReader reader;

    /** Starts the fake server and builds the reader the same way the application does. */
    @BeforeEach
    void start() {
        server.start();
        server.setUser(ADDRESS, "secret");
        InboxProperties settings = new InboxProperties(true, "imap", "localhost",
                server.getImap().getPort(), ADDRESS, "secret", "INBOX", Duration.ofSeconds(30), 3);

        // The receiver needs a small Spring context. The 30-second timer is not started here.
        spring = new AnnotationConfigApplicationContext();
        spring.register(IntegrationOnly.class);
        spring.registerBean(ImapMailReceiver.class,
                () -> new InboxPollingConfig().mailReceiver(settings, tickets));
        spring.refresh();
        reader = new InboxReader(spring.getBean(ImapMailReceiver.class));
    }

    @AfterEach
    void stop() {
        spring.close();
        server.stop();
    }

    /** All four fields are read from a simple email. */
    @Test
    void readsPlainTextEmail() throws Exception {
        MimeMessage message = newMessage("Error 502");
        message.setText("Payment page is down");
        Transport.send(message);

        IncomingEmail email = reader.readEmails().get(0);

        assertThat(email.sender()).isEqualTo("asha@client.com");
        assertThat(email.subject()).isEqualTo("Error 502");
        assertThat(email.body()).isEqualTo("Payment page is down");
        assertThat(email.messageId()).isEqualTo(message.getMessageID());
    }

    /** Gmail sends text and HTML together; we want the text. */
    @Test
    void choosesPlainTextOverHtml() throws Exception {
        MimeBodyPart text = new MimeBodyPart();
        text.setText("Cannot log in");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<b>Cannot log in</b>", "text/html");
        MimeMessage message = newMessage("Login");
        message.setContent(new MimeMultipart("alternative", text, html));
        Transport.send(message);

        assertThat(reader.readEmails().get(0).body()).isEqualTo("Cannot log in");
    }

    /** An email with only HTML gives readable text. */
    @Test
    void readsHtmlOnlyEmail() throws Exception {
        MimeMessage message = newMessage("Error 502");
        message.setContent("<p>Payment page</p><p>is <b>down</b></p>", "text/html");
        Transport.send(message);

        assertThat(reader.readEmails().get(0).body()).isEqualTo("Payment page\nis down");
    }

    /** An attached log file is not mistaken for the message. */
    @Test
    void ignoresAttachedTextFile() throws Exception {
        MimeBodyPart log = new MimeBodyPart();
        log.setText("line 1 of the log");
        log.setFileName("app.log");
        log.setDisposition(Part.ATTACHMENT);
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<p>Log is attached</p>", "text/html");
        MimeMessage message = newMessage("Log");
        message.setContent(new MimeMultipart("mixed", log, html));
        Transport.send(message);

        assertThat(reader.readEmails().get(0).body()).isEqualTo("Log is attached");
    }

    /** Only reading is not enough: without a ticket, the email stays unread and comes back. */
    @Test
    void leavesEmailUnread() throws Exception {
        MimeMessage message = newMessage("Error 502");
        message.setText("Down");
        Transport.send(message);

        List<IncomingEmail> first = reader.readEmails();
        List<IncomingEmail> second = reader.readEmails();

        assertThat(second).isEqualTo(first).hasSize(1);
        assertThat(server.getReceivedMessages()[0].isSet(Flags.Flag.SEEN)).isFalse();
    }

    /** An email with a ticket is not read again, but a new one is. */
    @Test
    void skipsEmailWithTicket() throws Exception {
        MimeMessage first = newMessage("First");
        first.setText("one");
        Transport.send(first);
        String firstId = reader.readEmails().get(0).messageId();
        when(tickets.hasTicketFor(firstId)).thenReturn(true);

        MimeMessage second = newMessage("Second");
        second.setText("two");
        Transport.send(second);

        assertThat(reader.readEmails()).extracting(IncomingEmail::subject).containsExactly("Second");
    }

    /** An email without a Message-ID header is also handled only once. */
    @Test
    void skipsEmailWithTicketButNoMessageId() throws Exception {
        MimeMessage message = new MimeMessage(server.getSmtp().createSession()) {
            @Override
            protected void updateMessageID() {
                // leaves the header out
            }
        };
        message.setFrom("old-system@client.com");
        message.setRecipients(Message.RecipientType.TO, ADDRESS);
        message.setSubject("Disk full");
        message.setSentDate(new Date());
        message.setText("95% used");
        Transport.send(message);

        String id = reader.readEmails().get(0).messageId();
        when(tickets.hasTicketFor(id)).thenReturn(true);

        assertThat(id).startsWith("no-id:");
        assertThat(reader.readEmails()).isEmpty();
    }

    private MimeMessage newMessage(String subject) throws Exception {
        MimeMessage message = new MimeMessage(server.getSmtp().createSession());
        message.setFrom(new InternetAddress("asha@client.com", "Asha"));
        message.setRecipients(Message.RecipientType.TO, ADDRESS);
        message.setSubject(subject);
        return message;
    }

    @Configuration
    @EnableIntegration
    static class IntegrationOnly {
    }
}
