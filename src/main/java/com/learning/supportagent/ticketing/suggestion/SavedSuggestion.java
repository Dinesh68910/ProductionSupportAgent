package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.agent.SuggestedFix;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** The suggestion for one ticket. Each object is one row of the {@code ticket_suggestions} table. */
@Entity
@Table(name = "ticket_suggestions")
public class SavedSuggestion {

    /** The id of the ticket is also the id of its suggestion. */
    @Id
    private Long ticketId;

    @Enumerated(EnumType.STRING)
    private SuggestionState state;

    private int failures;
    private Instant nextTryAt;
    private String sourceTicket;
    private String fix;

    /** The team that works on the ticket if there is no fix, or null. */
    private String team;

    /** Only for JPA, which creates an empty object and then fills it from the row. */
    protected SavedSuggestion() {
    }

    /** Creates a suggestion that waits for the model. It is not saved yet. */
    SavedSuggestion(Long ticketId) {
        this.ticketId = ticketId;
        this.state = SuggestionState.WAITING;
    }

    /** Keeps the answer of the model. */
    void suggested(SuggestedFix answer) {
        change(SuggestionState.SUGGESTED, null, answer.ticket(), answer.fix(), null);
    }

    /** Hands the ticket to a team, because no solved ticket is similar. */
    void noMatch(String team) {
        change(SuggestionState.NO_MATCH, null, null, null, team);
    }

    /** Counts a failed try, and plans the next one. */
    void tryAgainAt(Instant time) {
        failures++;
        change(SuggestionState.WAITING, time, null, null, null);
    }

    /** Stops trying, and hands the ticket to a team. */
    void giveUp(String team) {
        change(SuggestionState.FAILED, null, null, null, team);
    }

    /** Sets all fields together, so that nothing from an earlier state is left. */
    private void change(SuggestionState state, Instant nextTryAt, String sourceTicket, String fix,
                        String team) {
        this.state = state;
        this.nextTryAt = nextTryAt;
        this.sourceTicket = sourceTicket;
        this.fix = fix;
        this.team = team;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public SuggestionState getState() {
        return state;
    }

    public int getFailures() {
        return failures;
    }

    public String getSourceTicket() {
        return sourceTicket;
    }

    public String getFix() {
        return fix;
    }

    public String getTeam() {
        return team;
    }
}
