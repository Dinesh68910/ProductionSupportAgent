package com.learning.supportagent.agent;

/** How fast somebody should help. Explained to the model in the system prompt, like {@link Category}. */
public enum Urgency {

    /** A question, or everybody can still work. */
    LOW,

    /** One person cannot work, or a function is broken. */
    MEDIUM,

    /** Customers or many users cannot work. */
    HIGH
}
