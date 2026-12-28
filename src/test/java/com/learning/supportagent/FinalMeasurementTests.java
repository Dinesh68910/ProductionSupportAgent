package com.learning.supportagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.analysis.AnalysisState;
import com.learning.supportagent.ticketing.analysis.SavedAnalysis;
import com.learning.supportagent.ticketing.analysis.SavedAnalysisRepository;
import com.learning.supportagent.ticketing.suggestion.SavedSuggestion;
import com.learning.supportagent.ticketing.suggestion.SavedSuggestionRepository;
import com.learning.supportagent.ticketing.suggestion.SuggestionState;
import jakarta.mail.Message;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Measures the four success measures of the project with 30 new emails. The whole app runs, with both
 * real models and the normal settings. Only the mailbox and the database are temporary, so no real email
 * is read or sent. Takes about five minutes. Skipped unless the test is started with
 * {@code -Dollama=true}.
 */
@EnabledIfSystemProperty(named = "ollama", matches = "true")
@SpringBootTest(properties = {
        "inbox.enabled=true",
        "inbox.protocol=imap",
        "inbox.host=localhost",
        "spring.mail.host=localhost",
        // No encryption: the fake server has only a self-made certificate, which Java refuses.
        "spring.mail.properties.[mail.smtp.starttls.enable]=false",
        "spring.mail.properties.[mail.smtp.starttls.required]=false",
        "reply.enabled=true",
        "demo.solved-tickets=true",
        "MAIL_USERNAME=support@example.com",
        "MAIL_PASSWORD=secret",
        "DB_PASSWORD=not-a-real-password"
})
@Import(TestDatabase.class)
@DirtiesContext // stops the timers when this class is finished
class FinalMeasurementTests {

    private static final GreenMail server = new GreenMail(ServerSetupTest.SMTP_IMAP);

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private SavedAnalysisRepository analyses;

    @Autowired
    private SavedSuggestionRepository suggestions;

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

    /** Sends the emails, waits until the agent has finished all of them, and compares its work with the answers. */
    @Test
    void measuresTheFourSuccessMeasures() throws Exception {
        List<FinalEmail> emails = FinalEmail.readAll();
        List<Instant> sent = sendAll(emails);
        await().atMost(Duration.ofMinutes(15)).pollInterval(Duration.ofSeconds(2)).until(() -> finished() == emails.size());

        var bySubject = tickets.findAll().stream().filter(ticket -> ticket.getId() > 1000)
                .collect(Collectors.toMap(Ticket::getSubject, Function.identity())); // fails if an email gave two tickets
        int categories = 0;
        int urgencies = 0;
        int suggested = 0;
        int rightSource = 0;
        int withMatch = 0;
        int givenToTeam = 0;
        int rightTeamOfGiven = 0;
        int rightTeam = 0;
        List<Long> waitedMillis = new ArrayList<>();
        for (int i = 0; i < emails.size(); i++) {
            FinalEmail email = emails.get(i);
            Ticket ticket = bySubject.get(email.subject());
            SavedAnalysis analysis = analyses.findById(ticket.getId()).orElseThrow();
            SavedSuggestion suggestion = suggestions.findById(ticket.getId()).orElse(null); // null after manual review
            waitedMillis.add(Duration.between(sent.get(i), ticket.getCreatedAt()).toMillis());

            boolean category = analysis.getCategory() == email.category();
            boolean urgency = analysis.getUrgency() == email.urgency();
            categories += category ? 1 : 0;
            urgencies += urgency ? 1 : 0;
            boolean hasFix = suggestion != null && suggestion.getState() == SuggestionState.SUGGESTED;
            String result = suggestion == null ? "manual review" : hasFix ? suggestion.getSourceTicket() : suggestion.getTeam();
            boolean right = result.equals(email.rightResult());
            withMatch += email.hasMatch() ? 1 : 0;
            if (hasFix) {
                suggested++;
                rightSource += right ? 1 : 0;
            } else {
                givenToTeam++;
                rightTeamOfGiven += result.equals(email.team()) ? 1 : 0;
                rightTeam += !email.hasMatch() && right ? 1 : 0;
            }

            System.out.printf("%n%2d. %s%n    %s category %s (right: %s)%n    %s urgency  %s (right: %s)%n"
                            + "    %s result   %s (right: %s)%n", i + 1, email.subject(),
                    mark(category), analysis.getCategory(), email.category(),
                    mark(urgency), analysis.getUrgency(), email.urgency(),
                    mark(right), result, email.rightResult());
            if (hasFix) {
                System.out.printf("    score %.2f, fix: %s%n", suggestion.getScore(), suggestion.getFix());
            }
        }
        System.out.printf("%nRESULT with %d emails, %d with a matching old ticket%n", emails.size(), withMatch);
        System.out.printf("1. Right category: %d of %d (right urgency: %d)%n", categories, emails.size(), urgencies);
        System.out.printf("2. Fixes suggested: %d, from the right old ticket: %d; emails with a matching ticket: %d. "
                + "A person must judge the text of each fix.%n", suggested, rightSource, withMatch);
        System.out.printf("3. Right team: %d of %d emails without a matching ticket; "
                        + "of all %d tickets given to a team: %d%n",
                rightTeam, emails.size() - withMatch, givenToTeam, rightTeamOfGiven);
        LongStream waited = waitedMillis.stream().mapToLong(Long::longValue);
        var time = waited.summaryStatistics();
        System.out.printf("4. Email received to ticket created: average %.1f, longest %.1f seconds%n",
                time.getAverage() / 1000, time.getMax() / 1000.0);

        // The models may make mistakes, and this test only reports how many. These two must always be right.
        assertThat(bySubject).hasSize(emails.size());
        for (int i = 0; i < emails.size(); i++) {
            assertThat(server.getReceivedMessagesForDomain(sender(i))).as("replies for email %d", i + 1).hasSize(1);
        }
    }

    /** Sends one email every two seconds, so they arrive at different moments between two checks of the inbox. */
    private List<Instant> sendAll(List<FinalEmail> emails) throws Exception {
        List<Instant> sent = new ArrayList<>();
        for (int i = 0; i < emails.size(); i++) {
            MimeMessage message = new MimeMessage(server.getSmtp().createSession());
            message.setFrom(sender(i));
            message.setRecipients(Message.RecipientType.TO, "support@example.com");
            message.setSubject(emails.get(i).subject(), "UTF-8");
            message.setText(emails.get(i).body(), "UTF-8");
            Transport.send(message);
            sent.add(Instant.now());
            Thread.sleep(2000);
        }
        return sent;
    }

    /** Every person has an own address, because the app answers one person only a few times per hour. */
    private static String sender(int index) {
        return "person" + (index + 1) + "@example.com";
    }

    /** Counts the tickets for which the agent has nothing more to do. */
    private long finished() {
        long done = suggestions.findAll().stream()
                .filter(suggestion -> suggestion.getState() != SuggestionState.WAITING).count();
        long forPerson = analyses.findAll().stream()
                .filter(analysis -> analysis.getState() == AnalysisState.MANUAL_REVIEW).count();
        return done + forPerson;
    }

    private static String mark(boolean right) {
        return right ? "right" : "WRONG";
    }
}
