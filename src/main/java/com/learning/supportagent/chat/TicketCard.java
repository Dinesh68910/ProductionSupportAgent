package com.learning.supportagent.chat;

import com.learning.supportagent.agent.Category;
import com.learning.supportagent.agent.Urgency;
import com.learning.supportagent.ticketing.TicketStatus;

/**
 * A ticket in an answer, with only what the card shows.
 *
 * @param category     chosen by the AI, or null
 * @param urgency      chosen by the AI, or null
 * @param manualReview true if the AI did not analyze the email
 * @param owner        the assigned person, otherwise the team, otherwise null
 */
public record TicketCard(long id, String subject, TicketStatus status, Category category, Urgency urgency,
                         boolean manualReview, String owner) {
}
