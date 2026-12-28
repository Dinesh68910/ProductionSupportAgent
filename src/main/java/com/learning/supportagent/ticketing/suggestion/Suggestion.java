package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.knowledge.SimilarTicket;

/**
 * A suggested fix with a checked source.
 *
 * @param source the old ticket that the model used, and how similar the search found it
 * @param fix    what to check and do now, written by the model. It can be wrong
 */
public record Suggestion(SimilarTicket source, String fix) {
}
