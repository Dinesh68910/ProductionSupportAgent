package com.learning.supportagent.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

/**
 * The conversation of one person. Spring creates one object for each login session, so nobody sees the
 * questions of somebody else. It is gone after the logout or a restart.
 *
 * <p>The methods are {@code synchronized}, because one person can have two browser tabs open.
 */
@Component
@SessionScope
public class ChatHistory {

    /** Older questions are forgotten, so a long session does not fill the memory. */
    static final int MAX_LENGTH = 20;

    private final List<Exchange> exchanges = new ArrayList<>();

    /** One question with its answer. */
    public record Exchange(String question, ChatAnswer answer, Instant time) {
    }

    /** Adds a question with its answer, and returns both together with the time. */
    public synchronized Exchange add(String question, ChatAnswer answer) {
        Exchange exchange = new Exchange(question, answer, Instant.now());
        exchanges.add(exchange);
        if (exchanges.size() > MAX_LENGTH) {
            exchanges.remove(0);
        }
        return exchange;
    }

    /** Returns a copy of the conversation, oldest first. */
    public synchronized List<Exchange> all() {
        return List.copyOf(exchanges);
    }

    /** Starts a new conversation. */
    public synchronized void clear() {
        exchanges.clear();
    }
}
