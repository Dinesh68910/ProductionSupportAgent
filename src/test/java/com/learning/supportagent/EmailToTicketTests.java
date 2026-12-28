package com.learning.supportagent;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.learning.supportagent.agent.Category;
import com.learning.supportagent.agent.EmailAnalyst;
import com.learning.supportagent.agent.FixAdvisor;
import com.learning.supportagent.agent.SuggestedFix;
import com.learning.supportagent.agent.TicketAnalysis;
import com.learning.supportagent.agent.Urgency;
import com.learning.supportagent.knowledge.TicketEmbeddingRepository;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketForm;
import com.learning.supportagent.ticketing.TicketMessage;
import com.learning.supportagent.ticketing.TicketMessageRepository;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.TicketService;
import com.learning.supportagent.ticketing.TicketStatus;
import com.learning.supportagent.ticketing.analysis.AnalysisState;
import com.learning.supportagent.ticketing.analysis.SavedAnalysis;
import com.learning.supportagent.ticketing.analysis.SavedAnalysisRepository;
import com.learning.supportagent.ticketing.suggestion.SavedSuggestion;
import com.learning.supportagent.ticketing.suggestion.SavedSuggestionRepository;
import com.learning.supportagent.ticketing.suggestion.SuggestionState;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import jakarta.mail.Message;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Runs the whole path: fake mailbox, timers, reader, handler, temporary database, reply and fake models. */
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
        "agent.analysis.check-interval=200ms",
        "agent.index.check-interval=200ms",
        "agent.suggestion.check-interval=200ms",
        "MAIL_USERNAME=support@example.com",
        "MAIL_PASSWORD=secret",
        "DB_PASSWORD=not-a-real-password"
})
@Import(TestDatabase.class)
@DirtiesContext // stops the timers when this class is finished
class EmailToTicketTests {

    private static final GreenMail server = new GreenMail(ServerSetupTest.SMTP_IMAP);

    /** The fake models give no answer before the test opens this. */
    private static final CountDownLatch modelsMayAnswer = new CountDownLatch(1);

    @TestConfiguration
    static class FakeModels {

        @Bean
        @Primary // used instead of the real one
        EmailAnalyst slowAnalyst() {
            return (subject, body) -> {
                waitForTest();
                return new TicketAnalysis(Category.OUTAGE, Urgency.HIGH, body, subject);
            };
        }

        @Bean
        @Primary
        EmbeddingModel slowEmbeddingModel() {
            return new EmbeddingModel() {
                @Override
                public Response<Embedding> embed(String text) {
                    waitForTest();
                    return Response.from(Embedding.from(new float[] {1, 0}));
                }
            };
        }

        @Bean
        @Primary
        FixAdvisor advisor() {
            return (tickets, problem) -> new SuggestedFix("TKT-901", problem + " / " + tickets);
        }

        private static void waitForTest() {
            try {
                modelsMayAnswer.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private SavedAnalysisRepository analyses;

    @Autowired
    private TicketMessageRepository messages;

    @Autowired
    private TicketEmbeddingRepository embeddings;

    @Autowired
    private SavedSuggestionRepository suggestions;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private JdbcClient database;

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
     * is added to the first ticket. All this happens while both models hang, so a slow AI does not stop
     * the emails. When the models answer at last, both tickets get their analysis, and an old solved
     * ticket gets its embedding. Then the search finds this old ticket, and its solution reaches the
     * model that suggests a fix. At the end, the first ticket is solved as well, and the solution of
     * this ticket reaches the model for the next email.
     */
    @Test
    void createsOneTicketAndOneReplyPerEmail() throws Exception {
        database.sql("""
                INSERT INTO tickets (id, message_id, sender, subject, body, status, created_at, solution)
                VALUES (901, '<old@example.com>', 'old@example.com', 'Old', 'x', 'RESOLVED', now(), 'Done')
                """).update();
        String firstId = send("asha@example.com", "Payment\0 page down", "Error 502"); // \0 cannot be stored as it is
        await().atMost(20, SECONDS).until(() -> tickets.count() == 2);
        send("no-reply@example.com", "Security alert", "New login");
        await().atMost(20, SECONDS).until(() -> tickets.count() == 3);
        MimeMessage reply = server.getReceivedMessagesForDomain("asha@example.com")[0];
        MimeMessage answer = newMessage("asha@example.com", "Re: Payment page down", "It works again");
        // What a mail program adds when someone presses "Reply".
        answer.setHeader("In-Reply-To", reply.getMessageID());
        answer.setHeader("References", firstId + "\r\n " + reply.getMessageID());
        Transport.send(answer);
        await().atMost(20, SECONDS).until(() -> messages.count() == 1);
        Thread.sleep(1000); // about five more checks

        assertThat(tickets.findAll()).extracting(Ticket::getNumber)
                .containsExactlyInAnyOrder("TKT-901", "TKT-1001", "TKT-1002");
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

        assertThat(analyses.count()).isZero();
        assertThat(embeddings.count()).isZero();
        modelsMayAnswer.countDown();
        await().atMost(20, SECONDS).until(() -> analyses.count() == 2 && embeddings.count() == 1);
        SavedAnalysis analysis = analyses.findById(1001L).orElseThrow();
        assertThat(analysis.getState()).isEqualTo(AnalysisState.DONE);
        assertThat(analysis.getSummary()).isEqualTo("Payment page down");

        await().atMost(20, SECONDS).until(() -> suggestions.count() == 2);
        SavedSuggestion suggestion = suggestions.findById(1001L).orElseThrow();
        assertThat(suggestion.getState()).isEqualTo(SuggestionState.SUGGESTED);
        assertThat(suggestion.getSourceTicket()).isEqualTo("TKT-901");
        assertThat(suggestion.getFix()).contains("Error 502", "Solution: Done");

        ticketService.update(1001L, new TicketForm(0, TicketStatus.RESOLVED, null, "Cleaned the disk"));
        send("ravi@example.com", "Cannot pay", "Error 502 again");
        await().atMost(20, SECONDS).until(() -> suggestions.count() == 3);
        assertThat(suggestions.findAll()).last().extracting(SavedSuggestion::getFix).asString()
                .contains("Error 502 again", "Ticket TKT-1001", "Solution: Cleaned the disk");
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
