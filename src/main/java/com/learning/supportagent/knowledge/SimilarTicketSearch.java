package com.learning.supportagent.knowledge;

import java.util.List;

/**
 * Finds solved tickets about a similar problem. An interface, so that pgvector could later do the
 * comparing inside the database without a change in the classes that use the search.
 */
public interface SimilarTicketSearch {

    /**
     * Returns the most similar solved tickets, best first. How many at most, and how similar they must
     * be, is set in {@code agent.search}.
     *
     * @param problem text of an email, or a few words such as {@code error 502}
     * @return the tickets; an empty list if none is similar enough
     * @throws RuntimeException if the embedding model does not answer
     */
    List<SimilarTicket> findSimilar(String problem);
}
