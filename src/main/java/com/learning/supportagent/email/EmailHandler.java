package com.learning.supportagent.email;

import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Decides what to do with one new email. For now: save it as a ticket. */
@Component
public class EmailHandler {

    private static final Logger log = LoggerFactory.getLogger(EmailHandler.class);

    private final TicketService tickets;

    public EmailHandler(TicketService tickets) {
        this.tickets = tickets;
    }

    /**
     * Creates a ticket for the email, unless it already has one.
     *
     * <p>An error is logged and not passed on, so one failing email cannot block the others. The
     * failed email still has no ticket, so the next check tries it again.
     */
    public void handle(IncomingEmail email) {
        try {
            // Normally filtered out earlier; this catches two copies of an email in one check.
            if (tickets.hasTicketFor(email.messageId())) {
                return;
            }
            Ticket ticket = tickets.create(
                    email.messageId(), email.sender(), email.subject(), email.body());
            log.info("{} created: \"{}\" from {}", ticket.getNumber(), ticket.getSubject(),
                    ticket.getSender());
        } catch (RuntimeException e) {
            log.error("No ticket created for email {}; the next check tries again",
                    email.messageId(), e);
        }
    }
}
