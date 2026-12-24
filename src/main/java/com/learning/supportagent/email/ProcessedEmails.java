package com.learning.supportagent.email;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Remembers which emails were already handled, by message ID.
 *
 * <p>Kept in memory for now, so it is empty again after a restart. In step 5.2 the tickets table
 * takes over this job.
 */
@Component
public class ProcessedEmails {

    private final Set<String> messageIds = ConcurrentHashMap.newKeySet();

    /** Returns true if this email has not been handled yet. */
    public boolean isNew(String messageId) {
        return !messageIds.contains(messageId);
    }

    /**
     * Records an email as handled. Call this only after the work is finished: if the work fails,
     * the email is still new and the next check tries it again.
     */
    public void markProcessed(String messageId) {
        messageIds.add(messageId);
    }
}
