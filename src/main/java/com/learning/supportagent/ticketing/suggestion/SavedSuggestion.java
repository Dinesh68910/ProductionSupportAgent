package com.learning.supportagent.ticketing.suggestion;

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

    /** How similar the old ticket is; null for suggestions from before step 10.1. */
    private Double score;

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

    /** Keeps the answer of the model, and where it comes from. */
    void suggested(Suggestion answer) {
        change(SuggestionState.SUGGESTED, null, answer, null);
    }

    /** Hands the ticket to a team, because no solved ticket is similar. */
    void noMatch(String team) {
        change(SuggestionState.NO_MATCH, null, null, team);
    }

    /** Counts a failed try, and plans the next one. */
    void tryAgainAt(Instant time) {
        failures++;
        change(SuggestionState.WAITING, time, null, null);
    }

    /** Stops trying, and hands the ticket to a team. */
    void giveUp(String team) {
        change(SuggestionState.FAILED, null, null, team);
    }

    /** Sets all fields together, so that nothing from an earlier state is left. */
    private void change(SuggestionState state, Instant nextTryAt, Suggestion answer, String team) {
        this.state = state;
        this.nextTryAt = nextTryAt;
        this.sourceTicket = answer == null ? null : answer.source().ticket().getNumber();
        this.score = answer == null ? null : answer.source().score();
        this.fix = answer == null ? null : answer.fix();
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

    public Double getScore() {
        return score;
    }

    public String getFix() {
        return fix;
    }

    public String getTeam() {
        return team;
    }
}
