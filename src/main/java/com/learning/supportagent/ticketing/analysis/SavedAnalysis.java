package com.learning.supportagent.ticketing.analysis;

import com.learning.supportagent.agent.Category;
import com.learning.supportagent.agent.TicketAnalysis;
import com.learning.supportagent.agent.Urgency;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** The AI analysis of one ticket. Each object is one row of the {@code ticket_analyses} table. */
@Entity
@Table(name = "ticket_analyses")
public class SavedAnalysis {

    /** The id of the ticket is also the id of its analysis. */
    @Id
    private Long ticketId;

    @Enumerated(EnumType.STRING)
    private AnalysisState state;

    private int failures;
    private Instant nextTryAt;
    private String reason;

    @Enumerated(EnumType.STRING)
    private Category category;

    @Enumerated(EnumType.STRING)
    private Urgency urgency;

    private String error;
    private String summary;

    /** Only for JPA, which creates an empty object and then fills it from the row. */
    protected SavedAnalysis() {
    }

    /** Creates an analysis that waits for the model. It is not saved yet. */
    SavedAnalysis(Long ticketId) {
        this.ticketId = ticketId;
        this.state = AnalysisState.WAITING;
    }

    /** Keeps the answer of the model. */
    void done(TicketAnalysis answer) {
        change(AnalysisState.DONE, null, null, answer);
    }

    /** Counts a failed try, and plans the next one. */
    void tryAgainAt(Instant time) {
        failures++;
        change(AnalysisState.WAITING, time, null, null);
    }

    /**
     * Hands the ticket over to a person.
     *
     * @param reason why, in words that an admin understands
     */
    void needsPerson(String reason) {
        change(AnalysisState.MANUAL_REVIEW, null, reason, null);
    }

    /** Sets all fields together, so that nothing from an earlier state is left. */
    private void change(AnalysisState state, Instant nextTryAt, String reason, TicketAnalysis answer) {
        this.state = state;
        this.nextTryAt = nextTryAt;
        this.reason = reason;
        this.category = answer == null ? null : answer.category();
        this.urgency = answer == null ? null : answer.urgency();
        this.error = answer == null ? null : answer.error();
        this.summary = answer == null ? null : answer.summary();
    }

    public Long getTicketId() {
        return ticketId;
    }

    public AnalysisState getState() {
        return state;
    }

    public int getFailures() {
        return failures;
    }

    public String getReason() {
        return reason;
    }

    public Category getCategory() {
        return category;
    }

    public Urgency getUrgency() {
        return urgency;
    }

    public String getError() {
        return error;
    }

    public String getSummary() {
        return summary;
    }
}
