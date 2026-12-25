package com.learning.supportagent.ticketing;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** The ticket actions that the rest of the application uses. */
@Service
public class TicketService {

    /** Finds TKT-1001 anywhere in a subject. At most 18 digits, so it always fits in a long. */
    private static final Pattern TICKET_NUMBER =
            Pattern.compile("\\bTKT-(\\d{1,18})\\b", Pattern.CASE_INSENSITIVE);

    private final TicketRepository tickets;
    private final TicketMessageRepository messages;

    public TicketService(TicketRepository tickets, TicketMessageRepository messages) {
        this.tickets = tickets;
        this.messages = messages;
    }

    /**
     * Tells whether an email already created a ticket or was added to one. Because the answer comes
     * from the database, it is still right after a restart.
     *
     * @param messageId ID of the email
     */
    public boolean hasTicketFor(String messageId) {
        return tickets.existsByMessageId(messageId) || messages.existsByMessageId(messageId);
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

    /**
     * Adds an email to an existing ticket, if it is a follow-up: it belongs to the same conversation
     * or has the ticket number in its subject, and the same person created that ticket.
     *
     * <p>The sender is checked because numbers are easy to guess. Without the check, a stranger could
     * write into any ticket.
     *
     * @param messageId  ID of the email
     * @param sender     email address of the sender
     * @param subject    subject of the email
     * @param body       clean text of the email
     * @param references IDs of the earlier emails in the same conversation
     * @return the ticket it was added to, or empty if this email is not a follow-up
     */
    public Optional<Ticket> addFollowUp(String messageId, String sender, String subject, String body,
                                        List<String> references) {
        Optional<Ticket> ticket = tickets
                .findFirstByMessageIdInAndSenderIgnoreCaseOrderByIdDesc(references, sender)
                .or(() -> findByNumberIn(subject)
                        .filter(found -> found.getSender().equalsIgnoreCase(sender)));
        ticket.ifPresent(found ->
                messages.save(new TicketMessage(found.getId(), messageId, sender, body)));
        return ticket;
    }

    /** Counts the tickets that one person created in the last hour. */
    public long countLastHour(String sender) {
        return tickets.countBySenderIgnoreCaseAndCreatedAtAfter(
                sender, Instant.now().minus(1, ChronoUnit.HOURS));
    }

    /** Finds the ticket whose number is in the text; the first number counts. */
    private Optional<Ticket> findByNumberIn(String text) {
        Matcher number = TICKET_NUMBER.matcher(text);
        return number.find() ? tickets.findById(Long.valueOf(number.group(1))) : Optional.empty();
    }
}
