package com.learning.supportagent.ticketing.dashboard;

import java.time.Duration;
import java.time.Instant;

/**
 * An open ticket that a person should look at soon.
 *
 * @param manualReview true if the AI did not analyze the email; otherwise the urgency is HIGH
 * @param owner        the assigned person, otherwise the team, otherwise null
 */
public record AttentionTicket(long id, String subject, String sender, boolean manualReview, String owner,
                              Instant createdAt) {

    /** Says how old the ticket is, for example {@code 2 h ago}. */
    public String age() {
        return age(Duration.between(createdAt, Instant.now()));
    }

    /** Uses the largest unit that fits, and rounds down: 119 minutes are {@code 1 h ago}. */
    static String age(Duration time) {
        if (time.toMinutes() < 1) {
            return "just now";
        }
        if (time.toHours() < 1) {
            return time.toMinutes() + " min ago";
        }
        if (time.toDays() < 1) {
            return time.toHours() + " h ago";
        }
        return time.toDays() == 1 ? "1 day ago" : time.toDays() + " days ago";
    }
}
