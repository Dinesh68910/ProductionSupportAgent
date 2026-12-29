package com.learning.supportagent.ticketing;

import com.learning.supportagent.ticketing.login.AppUser;
import com.learning.supportagent.ticketing.login.AppUserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The ticket actions that the rest of the application uses. */
@Service
public class TicketService {

    /** Finds TKT-1001 anywhere in a subject. At most 18 digits, so it always fits in a long. */
    private static final Pattern TICKET_NUMBER =
            Pattern.compile("\\bTKT-(\\d{1,18})\\b", Pattern.CASE_INSENSITIVE);

    /** What a person may type in the search box: TKT-1001 or only 1001. */
    private static final Pattern SEARCHED_NUMBER =
            Pattern.compile("(?:TKT-)?(\\d{1,18})", Pattern.CASE_INSENSITIVE);

    private static final int TICKETS_PER_PAGE = 20;

    private final TicketRepository tickets;
    private final TicketMessageRepository messages;
    private final AppUserRepository users;

    public TicketService(TicketRepository tickets, TicketMessageRepository messages,
                         AppUserRepository users) {
        this.tickets = tickets;
        this.messages = messages;
        this.users = users;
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

    /**
     * Returns one page of tickets, newest first.
     *
     * @param status only tickets with this status, or null for all
     * @param page   number of the page; the first one is 0, and negative numbers count as 0
     */
    public Page<Ticket> list(TicketStatus status, int page) {
        Pageable wanted = PageRequest.of(Math.max(page, 0), TICKETS_PER_PAGE,
                Sort.by("id").descending());
        return status == null ? tickets.findAll(wanted) : tickets.findByStatus(status, wanted);
    }

    /**
     * Counts all tickets by status, for the numbers above the ticket list.
     *
     * @return every status in the order of {@link TicketStatus}; 0 if no ticket has it
     */
    public Map<TicketStatus, Long> countByStatus() {
        Map<TicketStatus, Long> counts = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            counts.put(status, tickets.countByStatus(status));
        }
        return counts;
    }

    /**
     * Finds the ticket whose number a person typed.
     *
     * @param text {@code TKT-1001}, {@code tkt-1001} or {@code 1001}; spaces around it do not matter
     * @return the ticket, or empty if the text is not a number or no ticket has it
     */
    public Optional<Ticket> findByNumber(String text) {
        Matcher number = SEARCHED_NUMBER.matcher(text.strip());
        return number.matches() ? tickets.findById(Long.valueOf(number.group(1))) : Optional.empty();
    }

    /** Finds a ticket by its id, such as 1001. */
    public Optional<Ticket> find(long id) {
        return tickets.findById(id);
    }

    /** Returns the follow-up emails of a ticket, oldest first. */
    public List<TicketMessage> followUpsOf(Ticket ticket) {
        return messages.findByTicketIdOrderById(ticket.getId());
    }

    /**
     * Saves what an admin entered on the details page.
     *
     * @param id   id of the ticket, such as 1001
     * @param form the entered values
     * @throws TicketChangeRefusedException      if the values break a rule
     * @throws OptimisticLockingFailureException if somebody changed the ticket after the page was opened
     */
    @Transactional
    public void update(long id, TicketForm form) {
        Ticket ticket = tickets.findById(id).orElseThrow(
                () -> new TicketChangeRefusedException("This ticket does not exist."));
        if (ticket.getVersion() != form.version()) {
            throw new OptimisticLockingFailureException("Ticket " + id + " was changed by somebody else");
        }
        if (form.status() == null) {
            throw new TicketChangeRefusedException("Choose a status.");
        }
        AppUser assignee = form.assigneeId() == null ? null : users.findById(form.assigneeId())
                .orElseThrow(() -> new TicketChangeRefusedException("This person does not exist."));
        String solution = form.solution() == null || form.solution().isBlank()
                ? null : form.solution().strip();
        ticket.changeWork(form.status(), assignee, solution);
        tickets.saveAndFlush(ticket);
    }

    /** Finds the ticket whose number is in the text; the first number counts. */
    private Optional<Ticket> findByNumberIn(String text) {
        Matcher number = TICKET_NUMBER.matcher(text);
        return number.find() ? tickets.findById(Long.valueOf(number.group(1))) : Optional.empty();
    }
}
