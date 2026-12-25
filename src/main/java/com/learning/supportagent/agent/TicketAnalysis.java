package com.learning.supportagent.agent;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * What the model found in an email. LangChain4j tells the model to answer with exactly these fields,
 * and creates this record from the answer.
 *
 * @param category kind of problem
 * @param urgency  how fast somebody should help
 * @param error    error code or message from the email; empty if there is none
 * @param summary  the problem in one sentence
 */
public record TicketAnalysis(
        // Without "required", the model may leave a field out.
        @JsonProperty(required = true) Category category,
        @JsonProperty(required = true) Urgency urgency,
        @JsonProperty(required = true) String error,
        @JsonProperty(required = true) String summary) {

    /**
     * Checks the answer, because a model can leave something out.
     *
     * @throws IllegalArgumentException if the category, urgency or summary is missing
     */
    public TicketAnalysis {
        if (category == null || urgency == null || summary == null || summary.isBlank()) {
            throw new IllegalArgumentException("The analysis is not complete");
        }
        summary = summary.strip();
        // The prompt asks for the word "none", which the model follows better than an empty text.
        error = error == null || error.strip().equalsIgnoreCase("none") ? "" : error.strip();
    }
}
