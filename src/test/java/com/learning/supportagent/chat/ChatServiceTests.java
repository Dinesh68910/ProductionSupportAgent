package com.learning.supportagent.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.chat.ChatAnswer.Fact;
import com.learning.supportagent.chat.ChatAnswer.Source;
import com.learning.supportagent.ticketing.dashboard.DashboardService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Asks the chat about tickets in a temporary database. Each test's changes are undone. */
@SpringBootTest(properties = {
        "inbox.enabled=false",
        "agent.analysis.enabled=false",
        "agent.index.enabled=false",
        "agent.suggestion.enabled=false",
        "agent.ai.base-url=http://localhost:1", // nobody answers there: the chat must work without the AI
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password",
        "DB_PASSWORD=not-a-real-password"
})
@Import(TestDatabase.class)
@Transactional
class ChatServiceTests {

    private static final String ME = "me@example.com";

    @Autowired
    private ChatService chat;

    @Autowired
    private DashboardService dashboard;

    @Autowired
    private JdbcClient database;

    @BeforeEach
    void addPeople() {
        database.sql("INSERT INTO users (id, email, name, password_hash, created_at) VALUES "
                + "(98, 'me@example.com', 'Mina', 'x', now()), (99, 'p@example.com', 'Person', 'x', now())").update();
    }

    @ParameterizedTest
    @EnumSource(ChatTopic.class)
    void answersEveryQuestionWithoutAnyTicket(ChatTopic topic) {
        ChatAnswer answer = chat.answer(topic, ME);

        assertThat(answer.text()).isNotBlank();
        assertThat(answer.tickets()).isEmpty();
        assertThat(answer.facts()).filteredOn(fact -> fact.value().matches("\\d+"))
                .allMatch(fact -> fact.value().equals("0"));
    }

    /** Resolved tickets are in no list, except in "New today". */
    @Test
    void findsTheRightTickets() {
        tickets();

        assertThat(found(ChatTopic.HIGH_URGENCY)).containsExactly(1L);
        assertThat(found(ChatTopic.WITHOUT_PERSON)).containsExactly(1L, 4L);
        assertThat(found(ChatTopic.TO_DECIDE)).containsExactly(3L);
        assertThat(found(ChatTopic.MANUAL_REVIEW)).containsExactly(4L);
        assertThat(found(ChatTopic.MINE)).containsExactly(2L);
        assertThat(found(ChatTopic.NEW_TODAY)).containsExactly(3L, 4L, 5L);
    }

    @Test
    void givesTheSameNumbersAsTheDashboard() {
        tickets();

        assertThat(chat.answer(ChatTopic.SUMMARY, ME).facts()).containsExactly(
                new Fact("Total", "5"), new Fact("Open", "4"), new Fact("Resolved", "1"),
                new Fact("New today", "3"), new Fact("High urgency", "1"),
                new Fact("Without a person", "2"), new Fact("Waiting for a decision", "1"));
        assertThat(found(ChatTopic.HIGH_URGENCY)).hasSize((int) dashboard.numbers().highUrgency());
        assertThat(found(ChatTopic.TO_DECIDE)).hasSize((int) dashboard.numbers().toDecide());
        assertThat(found(ChatTopic.WITHOUT_PERSON)).hasSize((int) dashboard.numbers().withoutPerson());
        assertThat(found(ChatTopic.NEW_TODAY)).hasSize((int) dashboard.numbers().newToday());
        assertThat(chat.answer(ChatTopic.CATEGORIES, ME).facts()).hasSize(6).contains(new Fact("Outage", "2"));
        assertThat(chat.answer(ChatTopic.DECISIONS, ME).facts()).containsExactly(
                new Fact("Approved", "1"), new Fact("Rejected", "0"), new Fact("Still open", "1"));
    }

    /** The number in the sentence is the real one, although only ten tickets are shown. */
    @Test
    void showsTenOldestOfManyTickets() {
        assertThat(chat.answer(ChatTopic.WITHOUT_PERSON, ME).text()).isEqualTo("Every open ticket has a person.");
        ticket(1, "NEW", 0, null);
        assertThat(chat.answer(ChatTopic.WITHOUT_PERSON, ME).text()).isEqualTo("1 open ticket has no person yet.");
        for (int id = 2; id <= 12; id++) {
            ticket(id, "NEW", id, null); // the larger the number, the older
        }

        ChatAnswer answer = chat.answer(ChatTopic.WITHOUT_PERSON, ME);
        assertThat(answer.text()).isEqualTo("12 open tickets have no person yet. Here are the 10 oldest.");
        assertThat(answer.tickets()).hasSize(10).first().extracting(TicketCard::id).isEqualTo(12L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TKT-2", "tkt-2", " 2 "})
    void showsOneTicket(String question) {
        tickets();

        ChatAnswer answer = chat.answer(question, ME);
        assertThat(answer.tickets()).extracting(TicketCard::id, TicketCard::owner)
                .containsExactly(tuple(2L, "Mina"));
        assertThat(answer.facts()).containsExactly(
                new Fact("Summary", "Portal is down"), new Fact("Error", "None"),
                new Fact("Suggested fix", "Restart it"), new Fact("From old ticket", "TKT-924"),
                new Fact("Decision", "Approved by Person"));
        assertThat(answer.source()).isEqualTo(Source.DATABASE_WITH_AI);
    }

    @Test
    void showsReasonSolutionAndTicketsWithoutAnalysis() {
        tickets();
        ticket(6, "NEW", 0, null);

        assertThat(chat.answer("4", ME).facts()).containsExactly(new Fact("Manual review", "Looks harmful"));
        assertThat(chat.answer("5", ME).facts()).containsExactly(new Fact("Solution", "Done"));
        assertThat(chat.answer("6", ME).text()).startsWith("Nothing more is known");
    }

    @ParameterizedTest
    @CsvSource({
            "TKT-77, No ticket has the number TKT-77.",
            "99999999999999999999999, No ticket has the number 99999999999999999999999."
    })
    void saysThatNumberDoesNotExist(String question, String text) {
        assertThat(chat.answer(question, ME).text()).isEqualTo(text);
    }

    @Test
    void understandsOnlyExampleQuestions() {
        assertThat(chat.answer("  how many tickets ARE there ", ME)).isEqualTo(chat.answer(ChatTopic.SUMMARY, ME));
        assertThat(chat.answer("Approve TKT-1", ME).text()).isEqualTo(ChatService.NOT_UNDERSTOOD);
        assertThat(chat.answer("1' OR '1'='1", ME).text()).isEqualTo(ChatService.NOT_UNDERSTOOD);
    }

    /** Five tickets, oldest first. Each list of the chat finds different ones. */
    private void tickets() {
        ticket(1, "NEW", 3, null);
        ticket(2, "IN_PROGRESS", 2, 98);
        ticket(3, "IN_PROGRESS", 0, 99);
        ticket(4, "NEW", 0, null);
        ticket(5, "RESOLVED", 0, null);
        analysis(1, "DONE", "HIGH");
        analysis(2, "DONE", "LOW");
        database.sql("INSERT INTO ticket_analyses (ticket_id, state, failures, reason) "
                + "VALUES (4, 'MANUAL_REVIEW', 0, 'Looks harmful')").update();
        database.sql("INSERT INTO ticket_suggestions (ticket_id, state, failures, source_ticket, fix, decision, "
                + "decided_by, decided_at) VALUES (2, 'SUGGESTED', 0, 'TKT-924', 'Restart it', 'APPROVED', 99, now()), "
                + "(3, 'SUGGESTED', 0, 'TKT-924', 'Restart it', NULL, NULL, NULL)").update();
    }

    private void ticket(long id, String status, int daysAgo, Integer person) {
        database.sql("""
                INSERT INTO tickets (id, message_id, sender, subject, body, status, created_at, assignee_id, solution)
                VALUES (:id, :message, 'a@example.com', 'Portal down', 'x', :status, :created, :person, :solution)
                """).param("id", id).param("message", "<" + id + "@example.com>").param("status", status)
                .param("created", LocalDate.now().minusDays(daysAgo).atStartOfDay(ZoneId.systemDefault())
                        .toOffsetDateTime())
                .param("person", person).param("solution", status.equals("RESOLVED") ? "Done" : null).update();
    }

    private void analysis(long id, String state, String urgency) {
        database.sql("INSERT INTO ticket_analyses (ticket_id, state, failures, category, urgency, error, summary) "
                        + "VALUES (:id, :state, 0, 'OUTAGE', :urgency, '', 'Portal is down')")
                .param("id", id).param("state", state).param("urgency", urgency).update();
    }

    private List<Long> found(ChatTopic topic) {
        return chat.answer(topic, ME).tickets().stream().map(TicketCard::id).toList();
    }
}
