package com.learning.supportagent.chat;

import java.util.List;

/**
 * An answer of the chat. The page draws each part differently.
 *
 * @param text    the answer in one or two sentences
 * @param facts   names with values, such as "Open tickets: 7"; often empty
 * @param tickets tickets to click on; often empty
 * @param source  where the answer comes from
 */
public record ChatAnswer(String text, List<Fact> facts, List<TicketCard> tickets, Source source) {

    /** One name with its value. */
    public record Fact(String name, String value) {
    }

    /** Tells the reader how far an answer can be trusted. */
    public enum Source {

        DATABASE("From the database"),
        DATABASE_WITH_AI("From the database. The AI wrote the category, urgency, summary and fix. They can be wrong."),
        FIXED_TEXT("Fixed text");

        private final String label;

        Source(String label) {
            this.label = label;
        }

        /** Returns the text that people see below the answer. */
        public String getLabel() {
            return label;
        }
    }
}
