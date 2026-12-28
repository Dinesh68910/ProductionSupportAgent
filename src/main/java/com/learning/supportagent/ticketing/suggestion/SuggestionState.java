package com.learning.supportagent.ticketing.suggestion;

/** How far the suggestion for a ticket is. */
public enum SuggestionState {

    /** The last try failed, and there will be another one. */
    WAITING,

    /** The model suggested a fix. It can be wrong. */
    SUGGESTED,

    /** No solved ticket is similar enough, so a team works on the ticket. */
    NO_MATCH,

    /** The AI failed too often, so a team works on the ticket. */
    FAILED
}
