package com.learning.supportagent.agent;

/**
 * The kinds of problems. The model must choose one of these. What each one means is explained to it
 * in {@code prompts/analyze-email-system.txt}, so change both together.
 */
public enum Category {

    /** A system or page is down, very slow, or shows a server error. */
    OUTAGE,

    /** A person cannot log in, or a password or permission is missing. */
    ACCESS,

    /** Data or a report is missing, empty or wrong. */
    DATA,

    /** One function does not work, while the rest of the system does. */
    BUG,

    /** Somebody asks how to do something, and nothing is broken. */
    QUESTION,

    /** Everything else. */
    OTHER
}
