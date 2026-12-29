package com.learning.supportagent.chat;

import com.learning.supportagent.agent.Category;
import com.learning.supportagent.agent.Urgency;
import com.learning.supportagent.ticketing.TicketStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Finds the tickets for an answer. Every condition is a fixed text in this class. What a person types is
 * only ever a parameter, so a question can never change the SQL.
 */
@Component
public class TicketFinder {

    static final int MAX_CARDS = 10;

    private static final String OPEN = "ticket.status <> 'RESOLVED' AND ";

    private final JdbcClient database;

    public TicketFinder(JdbcClient database) {
        this.database = database;
    }

    /**
     * The tickets that were found.
     *
     * @param tickets the oldest ones, at most {@value #MAX_CARDS}
     * @param total   how many there are in the database
     */
    public record Found(List<TicketCard> tickets, long total) {
    }

    /** A card together with the number of all rows, which the database writes into each row. */
    private record Row(TicketCard card, long total) {
    }

    /** Finds the open tickets that the AI rated as HIGH. */
    public Found highUrgency() {
        return find(OPEN + "analysis.urgency = 'HIGH'", null);
    }

    /** Finds the open tickets that no person is assigned to. A team does not count as a person. */
    public Found withoutPerson() {
        return find(OPEN + "ticket.assignee_id IS NULL", null);
    }

    /** Finds the open tickets with a suggested fix that nobody has approved or rejected. */
    public Found toDecide() {
        return find(OPEN + "suggestion.state = 'SUGGESTED' AND suggestion.decision IS NULL", null);
    }

    /** Finds the open tickets whose email the AI did not analyze. */
    public Found manualReview() {
        return find(OPEN + "analysis.state = 'MANUAL_REVIEW'", null);
    }

    /** Finds the open tickets of one person. */
    public Found assignedTo(String email) {
        return find(OPEN + "person.email = lower(:value)", email);
    }

    /** Finds the tickets created since midnight in the time zone of this computer, whatever their status. */
    public Found newToday() {
        return find("ticket.created_at >= :value",
                LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime());
    }

    /** Finds one ticket by its id. */
    public Found one(long id) {
        return find("ticket.id = :value", id);
    }

    /**
     * Runs the query that all lists share.
     *
     * @param condition one of the fixed conditions above, never text from a person
     * @param value     replaces {@code :value} in the condition; null if there is none
     */
    private Found find(String condition, Object value) {
        List<Row> rows = database.sql("""
                        SELECT ticket.id, ticket.subject, ticket.status, analysis.category, analysis.urgency,
                               coalesce(analysis.state = 'MANUAL_REVIEW', false) AS manual_review,
                               coalesce(person.name, suggestion.team)            AS owner,
                               count(*) OVER ()                                  AS total
                        FROM tickets ticket
                        LEFT JOIN ticket_analyses analysis ON analysis.ticket_id = ticket.id
                        LEFT JOIN ticket_suggestions suggestion ON suggestion.ticket_id = ticket.id
                        LEFT JOIN users person ON person.id = ticket.assignee_id
                        WHERE\s""" + condition + """

                        ORDER BY ticket.created_at, ticket.id
                        LIMIT :limit
                        """)
                .param("value", value)
                .param("limit", MAX_CARDS)
                .query(TicketFinder::row).list();
        return new Found(rows.stream().map(Row::card).toList(), rows.isEmpty() ? 0 : rows.get(0).total());
    }

    /** Turns one row of the result into a card. */
    private static Row row(ResultSet row, int number) throws SQLException {
        String category = row.getString("category");
        String urgency = row.getString("urgency");
        TicketCard card = new TicketCard(row.getLong("id"), row.getString("subject"),
                TicketStatus.valueOf(row.getString("status")),
                category == null ? null : Category.valueOf(category),
                urgency == null ? null : Urgency.valueOf(urgency),
                row.getBoolean("manual_review"), row.getString("owner"));
        return new Row(card, row.getLong("total"));
    }
}
