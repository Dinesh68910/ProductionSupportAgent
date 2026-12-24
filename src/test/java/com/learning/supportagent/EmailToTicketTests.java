package com.learning.supportagent;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.TicketStatus;
import jakarta.mail.Message;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Runs the whole path: fake mailbox, timer, reader, handler and temporary database. */
@SpringBootTest(properties = {
        "inbox.enabled=true",
        "inbox.protocol=imap",
        "inbox.host=localhost",
        "inbox.poll-interval=200ms",
        "MAIL_USERNAME=support@example.com",
        "MAIL_PASSWORD=secret",
        "DB_PASSWORD=not-a-real-password"
})
@Import(TestDatabase.class)
@DirtiesContext // stops the timer when this class is finished
class EmailToTicketTests {

    private static final GreenMail server = new GreenMail(ServerSetupTest.SMTP_IMAP);

    @Autowired
    private TicketRepository tickets;

    /** Starts the fake mail server before Spring, and tells Spring its port. */
    @DynamicPropertySource
    static void startMailServer(DynamicPropertyRegistry settings) {
        server.start();
        server.setUser("support@example.com", "secret");
        settings.add("inbox.port", () -> server.getImap().getPort());
    }

    @AfterAll
    static void stopMailServer() {
        server.stop();
    }

    /**
     * One email gives exactly one ticket, although the inbox is checked many times. The second
     * email proves that later checks really ran.
     */
    @Test
    void createsOneTicketPerEmail() throws Exception {
        String firstId = send("Payment\0 page down", "Error 502"); // \0 cannot be stored as it is
        await().atMost(20, SECONDS).until(() -> tickets.count() == 1);
        send("Cannot log in", "Password refused");
        await().atMost(20, SECONDS).until(() -> tickets.count() == 2);
        Thread.sleep(1000); // about five more checks

        assertThat(tickets.findAll()).extracting(Ticket::getNumber)
                .containsExactlyInAnyOrder("TKT-1001", "TKT-1002");
        Ticket first = tickets.findById(1001L).orElseThrow();
        assertThat(first.getMessageId()).isEqualTo(firstId);
        assertThat(first.getSender()).isEqualTo("asha@example.com");
        assertThat(first.getSubject()).isEqualTo("Payment page down");
        assertThat(first.getBody()).isEqualTo("Error 502");
        assertThat(first.getStatus()).isEqualTo(TicketStatus.NEW);
    }

    /** Sends an email to the fake mailbox and returns its message ID. */
    private String send(String subject, String body) throws Exception {
        MimeMessage message = new MimeMessage(server.getSmtp().createSession());
        message.setFrom("asha@example.com");
        message.setRecipients(Message.RecipientType.TO, "support@example.com");
        message.setSubject(subject, "UTF-8");
        message.setText(body);
        Transport.send(message);
        return message.getMessageID();
    }
}
