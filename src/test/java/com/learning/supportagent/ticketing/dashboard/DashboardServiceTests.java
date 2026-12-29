package com.learning.supportagent.ticketing.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.agent.Category;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Counts in a temporary database. Each test's changes are undone. */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, DashboardService.class})
class DashboardServiceTests {

    @Autowired
    private DashboardService dashboard;

    @Autowired
    private JdbcClient database;

    @BeforeEach
    void addPerson() {
        database.sql("INSERT INTO users (id, email, name, password_hash, created_at) "
                        + "VALUES (99, 'p@example.com', 'Person', 'x', now())")
                .update();
    }

    @Test
    void countsNothingInEmptyDatabase() {
        assertThat(dashboard.numbers()).isEqualTo(new KeyNumbers(0, 0, 0, 0, 0, 0));
        assertThat(dashboard.needsAttention()).isEmpty();
        assertThat(dashboard.ticketsPerPeriod(Period.DAYS_30).total()).isZero();
        assertThat(dashboard.aiResults()).isEqualTo(new AiResults(0, 0, 0));
        assertThat(dashboard.decisions()).isEqualTo(new Decisions(0, 0, 0));
        assertThat(dashboard.categories()).hasSize(Category.values().length)
                .allMatch(row -> row.tickets() == 0);
    }

    /** The first and the last day count completely, the day before does not. Quiet days are 0. */
    @Test
    void countsTicketsPerDay() {
        LocalDate today = LocalDate.now();
        ticketAt(1, today.atStartOfDay());
        ticketAt(2, today.minusDays(1).atTime(23, 59, 59));
        ticketAt(3, today.minusDays(1).atStartOfDay());
        ticketAt(4, today.minusDays(6).atStartOfDay());
        ticketAt(5, today.minusDays(7).atTime(23, 59, 59));

        List<TicketChart.Count> week = dashboard.ticketsPerPeriod(Period.DAYS_7).counts();
        assertThat(week).extracting(TicketChart.Count::tickets).containsExactly(1L, 0L, 0L, 0L, 0L, 2L, 1L);
        assertThat(week.get(0).day()).isEqualTo(today.minusDays(6));
        assertThat(week.get(6).day()).isEqualTo(today);
        assertThat(dashboard.ticketsPerPeriod(Period.DAYS_30).counts()).hasSize(30);
        assertThat(dashboard.ticketsPerPeriod(Period.DAYS_30).total()).isEqualTo(5);
    }

    @Test
    void countsTicketsPerMonth() {
        LocalDate month = LocalDate.now().withDayOfMonth(1);
        ticketAt(1, month.atStartOfDay());
        ticketAt(2, month.minusDays(1).atTime(23, 59, 59));
        ticketAt(3, month.minusMonths(11).atStartOfDay());
        ticketAt(4, month.minusMonths(11).minusDays(1).atTime(23, 59, 59)); // too old

        assertThat(dashboard.ticketsPerPeriod(Period.MONTHS_12).counts())
                .extracting(TicketChart.Count::tickets)
                .containsExactly(1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 1L, 1L);
    }

    /** Waiting tickets are not counted. A resolved ticket without a decision is not open any more. */
    @Test
    void countsWhatAiAndPeopleDid() {
        for (int id = 1; id <= 12; id++) {
            ticket(id, id == 6 ? "RESOLVED" : "NEW", 0, null);
            analysis(id, id == 11 ? "MANUAL_REVIEW" : id == 12 ? "WAITING" : "DONE", null);
        }
        for (int id = 1; id <= 6; id++) {
            suggestion(id, "SUGGESTED", id <= 3);
        }
        database.sql("UPDATE ticket_suggestions SET decision = 'REJECTED' WHERE ticket_id = 3").update();
        suggestion(7, "NO_MATCH", false);
        suggestion(8, "FAILED", false);
        suggestion(9, "WAITING", false); // 10 has no suggestion yet

        assertThat(dashboard.aiResults()).isEqualTo(new AiResults(6, 2, 1));
        assertThat(dashboard.decisions()).isEqualTo(new Decisions(2, 1, 2));
        assertThat(dashboard.decisions().open()).isEqualTo(dashboard.numbers().toDecide());
    }

    @Test
    void countsCategories() {
        for (int id = 1; id <= 4; id++) {
            ticket(id, "NEW", 0, null);
            analysis(id, id == 4 ? "MANUAL_REVIEW" : "DONE", null);
        }
        database.sql("UPDATE ticket_analyses SET category = CASE WHEN ticket_id = 1 THEN 'ACCESS' ELSE 'DATA' END "
                + "WHERE state = 'DONE'").update();

        assertThat(dashboard.categories()).hasSize(Category.values().length)
                .startsWith(new CategoryCount(Category.DATA, 2), new CategoryCount(Category.ACCESS, 1),
                        new CategoryCount(Category.OUTAGE, 0));
    }

    /** Resolved tickets count only in "new today". Each number is different, so none can be mixed up. */
    @Test
    void countsEachNumber() {
        for (int id = 1; id <= 6; id++) {
            ticket(id, "NEW", id <= 3 ? 0 : 5, null); // 1, 2 and 3 are from today
        }
        ticket(7, "IN_PROGRESS", 5, 99L);
        ticket(8, "RESOLVED", 0, null);
        for (int id : new int[] {1, 7, 8}) {
            analysis(id, "DONE", "HIGH");
        }
        analysis(2, "DONE", "LOW");
        suggestion(1, "SUGGESTED", false);
        suggestion(2, "SUGGESTED", true);  // decided
        suggestion(3, "NO_MATCH", false);
        suggestion(4, "SUGGESTED", false);
        suggestion(5, "SUGGESTED", false);
        suggestion(8, "SUGGESTED", false); // resolved

        assertThat(dashboard.numbers()).isEqualTo(new KeyNumbers(7, 4, 2, 3, 6, 1));
    }

    /** The oldest four, with the person or the team. LOW, waiting and resolved tickets are left out. */
    @Test
    void findsTicketsThatNeedAttention() {
        for (int id = 1; id <= 8; id++) {
            ticket(id, id == 1 ? "RESOLVED" : "NEW", 20 - id, id == 4 ? 99L : null);
            if (id != 2) { // 2 waits for the AI
                analysis(id, id == 5 ? "MANUAL_REVIEW" : "DONE", id == 5 ? null : id == 3 ? "LOW" : "HIGH");
            }
        }
        suggestion(4, "NO_MATCH", false);
        suggestion(6, "NO_MATCH", false);

        assertThat(dashboard.needsAttention()).extracting(AttentionTicket::id).containsExactly(4L, 5L, 6L, 7L);
        assertThat(dashboard.needsAttention()).extracting(AttentionTicket::owner)
                .containsExactly("Person", null, "Test Team", null);
        assertThat(dashboard.needsAttention()).extracting(AttentionTicket::manualReview)
                .containsExactly(false, true, false, false);
        assertThat(dashboard.needsAttention().get(0).age()).isEqualTo("16 days ago");
    }

    @ParameterizedTest
    @CsvSource({"PT20S, just now", "PT-5S, just now", "PT59M, 59 min ago", "PT119M, 1 h ago", "PT47H, 1 day ago",
            "PT48H, 2 days ago"})
    void saysAge(Duration time, String text) {
        assertThat(AttentionTicket.age(time)).isEqualTo(text);
    }

    private void ticket(int id, String status, int daysAgo, Long person) {
        database.sql("""
                INSERT INTO tickets (id, message_id, sender, subject, body, status, created_at, assignee_id)
                VALUES (:id, :message, 'a@example.com', 'Subject', 'x', :status, now() - :days * interval '1 day', :person)
                """).param("id", id).param("message", "<" + id + "@example.com>").param("status", status)
                .param("days", daysAgo).param("person", person, java.sql.Types.BIGINT).update();
    }

    private void ticketAt(int id, LocalDateTime created) {
        ticket(id, "NEW", 0, null);
        database.sql("UPDATE tickets SET created_at = :created WHERE id = :id").param("id", id)
                .param("created", created.atZone(ZoneId.systemDefault()).toOffsetDateTime()).update();
    }

    private void analysis(int id, String state, String urgency) {
        database.sql("INSERT INTO ticket_analyses (ticket_id, state, failures, urgency) VALUES (:id, :state, 0, :urgency)")
                .param("id", id).param("state", state).param("urgency", urgency, java.sql.Types.VARCHAR).update();
    }

    private void suggestion(int id, String state, boolean decided) {
        database.sql("""
                INSERT INTO ticket_suggestions (ticket_id, state, failures, team, decision, decided_by, decided_at)
                VALUES (:id, :state, 0, 'Test Team', CASE WHEN :decided THEN 'APPROVED' END,
                        CASE WHEN :decided THEN 99 END, CASE WHEN :decided THEN now() END)
                """).param("id", id).param("state", state).param("decided", decided).update();
    }
}
