package com.learning.supportagent.ticketing;

import org.springframework.stereotype.Service;

/** The ticket actions that the rest of the application uses. */
@Service
public class TicketService {

    private final TicketRepository tickets;

    public TicketService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    /**
     * Tells whether an email already has a ticket. Because the answer comes from the database, it is
     * still right after a restart.
     *
     * @param messageId ID of the email
     */
    public boolean hasTicketFor(String messageId) {
        return tickets.existsByMessageId(messageId);
    }

    /**
     * Saves a new ticket with status {@code NEW}.
     *
     * @param messageId ID of the email that asks for help
     * @param sender    email address of the sender
     * @param subject   subject of the email
     * @param body      clean text of the email
     * @return the saved ticket, which now has its number
     * @throws org.springframework.dao.DataIntegrityViolationException if the email has a ticket
     */
    public Ticket create(String messageId, String sender, String subject, String body) {
        return tickets.save(new Ticket(messageId, sender, subject, body));
    }
}
