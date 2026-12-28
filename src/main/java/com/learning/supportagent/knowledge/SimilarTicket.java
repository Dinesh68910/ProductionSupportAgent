package com.learning.supportagent.knowledge;

import com.learning.supportagent.ticketing.Ticket;

/**
 * A solved ticket that the search found.
 *
 * @param ticket the solved ticket, with its solution
 * @param score  cosine similarity; higher is more similar, but it is not a percentage
 */
public record SimilarTicket(Ticket ticket, double score) {
}
