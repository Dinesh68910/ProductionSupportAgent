package com.learning.supportagent.ticketing;

/** A change that breaks a ticket rule. The message is shown to the admin. */
public class TicketChangeRefusedException extends RuntimeException {

    public TicketChangeRefusedException(String message) {
        super(message);
    }
}
