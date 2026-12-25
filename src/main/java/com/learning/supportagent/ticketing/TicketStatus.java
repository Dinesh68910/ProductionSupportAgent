package com.learning.supportagent.ticketing;

/** The stages of a ticket, in the order in which a ticket goes through them. */
public enum TicketStatus {

    /** Just created from an email; nobody has looked at it yet. */
    NEW("New"),

    /** Somebody is working on it. */
    IN_PROGRESS("In progress"),

    /** The problem is solved. */
    RESOLVED("Resolved");

    private final String label;

    TicketStatus(String label) {
        this.label = label;
    }

    /** Returns the text that people see on the pages. */
    public String getLabel() {
        return label;
    }
}
