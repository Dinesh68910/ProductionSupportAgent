package com.learning.supportagent.email;

import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketService;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Decides what to do with one new email. Add it to a ticket, or create a new one. */
@Component
public class EmailHandler {

    private static final Logger log = LoggerFactory.getLogger(EmailHandler.class);

    private final TicketService tickets;
    private final TicketReplySender replies;

    public EmailHandler(TicketService tickets, TicketReplySender replies) {
        this.tickets = tickets;
        this.replies = replies;
    }

    /**
     * Adds a follow-up email to its ticket. Any other email gets a new ticket and a reply.
     *
     * <p>An error is logged and not passed on, so one failing email cannot block the others. The
     * failed email is still not saved, so the next check tries it again.
     */
    public void handle(IncomingEmail email) {
        Ticket ticket;
        try {
            // Normally filtered out earlier; this catches two copies of an email in one check.
            if (tickets.hasTicketFor(email.messageId())) {
                return;
            }
            Optional<Ticket> existing = tickets.addFollowUp(email.messageId(), email.sender(),
                    email.subject(), email.body(), email.references());
            if (existing.isPresent()) {
                log.info("{}: follow-up added from {}", existing.get().getNumber(), email.sender());
                return; // no reply: the sender already got one
            }
            ticket = tickets.create(
                    email.messageId(), email.sender(), email.subject(), email.body());
            log.info("{} created: \"{}\" from {}", ticket.getNumber(), ticket.getSubject(),
                    ticket.getSender());
        } catch (RuntimeException e) {
            log.error("Email {} was not saved; the next check tries again",
                    email.messageId(), e);
            return;
        }
        replies.sendTicketCreated(ticket.getNumber(), email); // only after the ticket is saved
    }
}
