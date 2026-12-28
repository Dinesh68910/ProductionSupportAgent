package com.learning.supportagent.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The fix that the model suggests. LangChain4j creates this record from the answer.
 *
 * @param ticket number of the old ticket that the model used, such as {@code TKT-924}. The model can
 *               write a number that does not exist; {@code FixSuggester} checks it
 * @param fix    what to check and do now
 */
public record SuggestedFix(
        // The model writes the fields in this order: first it chooses the ticket, then it uses it.
        @JsonProperty(required = true) String ticket,
        @JsonProperty(required = true) String fix) {

    /**
     * Checks the answer, because a model can leave something out.
     *
     * @throws IllegalArgumentException if the ticket or the fix is missing
     */
    public SuggestedFix {
        if (ticket == null || ticket.isBlank() || fix == null || fix.isBlank()) {
            throw new IllegalArgumentException("The suggestion is not complete");
        }
        ticket = ticket.strip();
        fix = fix.strip();
    }
}
