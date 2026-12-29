package com.learning.supportagent.ticketing.dashboard;

import com.learning.supportagent.agent.Category;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Reads the numbers for the dashboard. It only reads what is saved: no AI is asked and nothing changes.
 *
 * <p>This is SQL and not a repository, because the database counts. Java then gets one row with numbers
 * instead of every ticket with its text.
 */
@Service
public class DashboardService {

    private static final int ATTENTION_CARDS = 4;

    private final JdbcClient database;

    public DashboardService(JdbcClient database) {
        this.database = database;
    }

    /**
     * Counts the tickets for the large numbers and for the blue card. "Today" starts at midnight in the
     * time zone of this computer.
     */
    public KeyNumbers numbers() {
        return database.sql("""
                        SELECT count(*) FILTER (WHERE open)                          AS open,
                               count(*) FILTER (WHERE created_at >= :today)          AS new_today,
                               count(*) FILTER (WHERE open AND high)                 AS high_urgency,
                               count(*) FILTER (WHERE open AND undecided)            AS to_decide,
                               count(*) FILTER (WHERE open AND alone)                AS without_person,
                               count(*) FILTER (WHERE open AND alone AND high)       AS high_without_person
                        FROM (SELECT ticket.created_at,
                                     ticket.status <> 'RESOLVED'  AS open,
                                     ticket.assignee_id IS NULL   AS alone,
                                     analysis.urgency = 'HIGH'    AS high,
                                     suggestion.state = 'SUGGESTED' AND suggestion.decision IS NULL AS undecided
                              FROM tickets ticket
                              LEFT JOIN ticket_analyses analysis ON analysis.ticket_id = ticket.id
                              LEFT JOIN ticket_suggestions suggestion ON suggestion.ticket_id = ticket.id) facts
                        """)
                .param("today", startOf(LocalDate.now()))
                .query(KeyNumbers.class).single();
    }

    /**
     * Finds the open tickets that are rated as HIGH or that the AI did not analyze. The oldest come first,
     * because these people have waited longest.
     *
     * @return at most four tickets
     */
    public List<AttentionTicket> needsAttention() {
        return database.sql("""
                        SELECT ticket.id, ticket.subject, ticket.sender, ticket.created_at,
                               analysis.state = 'MANUAL_REVIEW'         AS manual_review,
                               coalesce(person.name, suggestion.team)   AS owner
                        FROM tickets ticket
                        JOIN ticket_analyses analysis ON analysis.ticket_id = ticket.id
                        LEFT JOIN ticket_suggestions suggestion ON suggestion.ticket_id = ticket.id
                        LEFT JOIN users person ON person.id = ticket.assignee_id
                        WHERE ticket.status <> 'RESOLVED'
                          AND (analysis.urgency = 'HIGH' OR analysis.state = 'MANUAL_REVIEW')
                        ORDER BY ticket.created_at, ticket.id
                        LIMIT :limit
                        """)
                .param("limit", ATTENTION_CARDS)
                .query(DashboardService::attentionTicket).list();
    }

    /**
     * Counts the new tickets for each day or month. {@code generate_series} makes one row for every day, so a
     * day without tickets is in the chart as 0. Without it, the line would jump over quiet days.
     */
    public TicketChart ticketsPerPeriod(Period period) {
        LocalDate today = LocalDate.now();
        List<TicketChart.Count> counts = database.sql("""
                        SELECT start, count(ticket.id) AS tickets
                        FROM generate_series(cast(:first AS timestamptz), cast(:last AS timestamptz),
                                             cast(:step AS interval)) AS start
                        LEFT JOIN tickets ticket ON ticket.created_at >= start
                                                AND ticket.created_at < start + cast(:step AS interval)
                        GROUP BY start
                        ORDER BY start
                        """)
                .param("first", startOf(period.firstDay(today)))
                .param("last", startOf(today))
                .param("step", period.step())
                .query((row, number) -> new TicketChart.Count(
                        row.getObject("start", OffsetDateTime.class).atZoneSameInstant(ZoneId.systemDefault())
                                .toLocalDate(), row.getLong("tickets")))
                .list();
        return new TicketChart(period, counts);
    }

    /** Counts what the AI did with all tickets so far. */
    public AiResults aiResults() {
        return database.sql("""
                        SELECT count(*) FILTER (WHERE suggestion.state = 'SUGGESTED')             AS fix_suggested,
                               count(*) FILTER (WHERE suggestion.state IN ('NO_MATCH', 'FAILED')) AS given_to_team,
                               count(*) FILTER (WHERE analysis.state = 'MANUAL_REVIEW')           AS manual_review
                        FROM ticket_analyses analysis
                        LEFT JOIN ticket_suggestions suggestion ON suggestion.ticket_id = analysis.ticket_id
                        """)
                .query(AiResults.class).single();
    }

    /** Counts what people decided about all suggested fixes so far. */
    public Decisions decisions() {
        return database.sql("""
                        SELECT count(*) FILTER (WHERE decision = 'APPROVED') AS approved,
                               count(*) FILTER (WHERE decision = 'REJECTED') AS rejected,
                               count(*) FILTER (WHERE decision IS NULL AND ticket.status <> 'RESOLVED') AS open
                        FROM ticket_suggestions suggestion
                        JOIN tickets ticket ON ticket.id = suggestion.ticket_id
                        WHERE suggestion.state = 'SUGGESTED'
                        """)
                .query(Decisions.class).single();
    }

    /** Counts the analyzed tickets of every category, the largest number first, also those with 0. */
    public List<CategoryCount> categories() {
        Map<Category, Long> found = new EnumMap<>(Category.class);
        database.sql("SELECT category, count(*) AS tickets FROM ticket_analyses WHERE category IS NOT NULL "
                        + "GROUP BY category")
                .query((row, number) ->
                        found.put(Category.valueOf(row.getString("category")), row.getLong("tickets")))
                .list();
        return Arrays.stream(Category.values())
                .map(category -> new CategoryCount(category, found.getOrDefault(category, 0L)))
                .sorted(Comparator.comparingLong(CategoryCount::tickets).reversed())
                .toList();
    }

    /** Returns midnight of a day in the time zone of this computer. */
    private static OffsetDateTime startOf(LocalDate day) {
        return day.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
    }

    /** Turns one row of the result into a record. */
    private static AttentionTicket attentionTicket(ResultSet row, int number) throws SQLException {
        return new AttentionTicket(row.getLong("id"), row.getString("subject"), row.getString("sender"),
                row.getBoolean("manual_review"), row.getString("owner"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
