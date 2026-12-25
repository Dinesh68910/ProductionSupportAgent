package com.learning.supportagent;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketMessage;
import com.learning.supportagent.ticketing.TicketMessageRepository;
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

/** Runs the whole path: fake mailbox, timer, reader, handler, temporary database and reply. */
@SpringBootTest(properties = {
        "inbox.enabled=true",
        "inbox.protocol=imap",
        "inbox.host=localhost",
        "inbox.poll-interval=200ms",
        "spring.mail.host=localhost",
        // No encryption: the fake server has only a self-made certificate, which Java refuses.
        "spring.mail.properties.[mail.smtp.starttls.enable]=false",
        "spring.mail.properties.[mail.smtp.starttls.required]=false",
        "reply.enabled=true",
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

    @Autowired
    private TicketMessageRepository messages;

    /** Starts the fake mail server before Spring, and tells Spring its ports. */
    @DynamicPropertySource
    static void startMailServer(DynamicPropertyRegistry settings) {
        server.start();
        server.setUser("support@example.com", "secret");
        settings.add("inbox.port", () -> server.getImap().getPort());
        settings.add("spring.mail.port", () -> server.getSmtp().getPort());
    }

    @AfterAll
    static void stopMailServer() {
        server.stop();
    }

    /**
     * One email gives exactly one ticket and one reply, although the inbox is checked many times.
     * The second email is automatic: it gives a ticket but no reply. The third answers our reply: it
     * is added to the first ticket.
     */
    @Test
    void createsOneTicketAndOneReplyPerEmail() throws Exception {
        String firstId = send("asha@example.com", "Payment\0 page down", "Error 502"); // \0 cannot be stored as it is
        await().atMost(20, SECONDS).until(() -> tickets.count() == 1);
        send("no-reply@example.com", "Security alert", "New login");
        await().atMost(20, SECONDS).until(() -> tickets.count() == 2);
        MimeMessage reply = server.getReceivedMessagesForDomain("asha@example.com")[0];
        MimeMessage answer = newMessage("asha@example.com", "Re: Payment page down", "It works again");
        // What a mail program adds when someone presses "Reply".
        answer.setHeader("In-Reply-To", reply.getMessageID());
        answer.setHeader("References", firstId + "\r\n " + reply.getMessageID());
        Transport.send(answer);
        await().atMost(20, SECONDS).until(() -> messages.count() == 1);
        Thread.sleep(1000); // about five more checks

        assertThat(tickets.findAll()).extracting(Ticket::getNumber)
                .containsExactlyInAnyOrder("TKT-1001", "TKT-1002");
        Ticket first = tickets.findById(1001L).orElseThrow();
        assertThat(first.getMessageId()).isEqualTo(firstId);
        assertThat(first.getSender()).isEqualTo("asha@example.com");
        assertThat(first.getSubject()).isEqualTo("Payment page down");
        assertThat(first.getBody()).isEqualTo("Error 502");
        assertThat(first.getStatus()).isEqualTo(TicketStatus.NEW);

        assertThat(messages.findByTicketIdOrderById(1001L)).extracting(TicketMessage::getBody)
                .containsExactly("It works again");

        assertThat(server.getReceivedMessagesForDomain("no-reply@example.com")).isEmpty();
        MimeMessage[] replies = server.getReceivedMessagesForDomain("asha@example.com");
        assertThat(replies).hasSize(1);
        assertThat(replies[0].getSubject()).isEqualTo("Re: Payment page down"); // same conversation
        assertThat(replies[0].getFrom()[0]).hasToString("Support Team <support@example.com>");
        assertThat(replies[0].getHeader("Auto-Submitted")).containsExactly("auto-replied");
        assertThat(replies[0].getHeader("In-Reply-To")).containsExactly(firstId);
        assertThat(replies[0].getHeader("References")).containsExactly(firstId);
        assertThat(GreenMailUtil.getBody(replies[0]))
                .contains("text/plain", "text/html", "[TKT-1001] Ticket created", "Kind regards")
                .doesNotContain("{{")         // every placeholder was filled in
                .doesNotContain("Error 502"); // the reply never repeats the email's text
    }

    /** Sends an email to the fake mailbox and returns its message ID. */
    private String send(String from, String subject, String body) throws Exception {
        MimeMessage message = newMessage(from, subject, body);
        Transport.send(message);
        return message.getMessageID();
    }

    private static MimeMessage newMessage(String from, String subject, String body) throws Exception {
        MimeMessage message = new MimeMessage(server.getSmtp().createSession());
        message.setFrom(from);
        message.setRecipients(Message.RecipientType.TO, "support@example.com");
        message.setSubject(subject, "UTF-8");
        message.setText(body);
        return message;
    }
}
