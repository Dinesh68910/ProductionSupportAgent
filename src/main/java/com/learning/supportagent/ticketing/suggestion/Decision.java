package com.learning.supportagent.ticketing.suggestion;

/** What an admin decided about a suggested fix. */
public enum Decision {

    /** The fix fits the problem. Nothing is done automatically: a person still carries it out. */
    APPROVED,

    /** The fix does not fit, so a team works on the ticket. */
    REJECTED
}
