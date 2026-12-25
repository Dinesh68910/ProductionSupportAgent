package com.learning.supportagent.ticketing;

import com.learning.supportagent.ticketing.login.AppUser;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** One support ticket. Each object is one row of the {@code tickets} table. */
@Entity
@Table(name = "tickets")
public class Ticket {

    /** Chosen by the database when the ticket is saved; null before that. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The ID of the email that created this ticket. */
    private String messageId;

    private String sender;
    private String subject;
    private String body;

    /** Saved as text ("NEW"), so the table is readable and the enum order can change safely. */
    @Enumerated(EnumType.STRING)
    private TicketStatus status;

    private Instant createdAt;

    /** The admin who works on the ticket, or null. Loaded with the ticket, because pages show it. */
    @ManyToOne
    private AppUser assignee;

    /** How the problem was solved, or null. */
    private String solution;

    /** JPA adds 1 at every change and refuses to save over a newer version. */
    @Version
    private long version;

    /** Only for JPA, which creates an empty object and then fills it from the row. */
    protected Ticket() {
    }

    /**
     * Creates a ticket with status {@code NEW} and the current time. It is not saved yet.
     *
     * @param messageId ID of the email, used to avoid creating a second ticket for it
     * @param sender    email address of the person asking for help
     * @param subject   subject of the email
     * @param body      clean text of the email
     */
    public Ticket(String messageId, String sender, String subject, String body) {
        this.messageId = messageId;
        this.sender = sender;
        this.subject = subject;
        this.body = body;
        this.status = TicketStatus.NEW;
        this.createdAt = Instant.now();
    }

    /**
     * Changes the work on this ticket.
     *
     * @param status   new status
     * @param assignee admin who works on it, or null for nobody
     * @param solution how the problem was solved, or null
     * @throws TicketChangeRefusedException if a resolved ticket would have no solution
     */
    void changeWork(TicketStatus status, AppUser assignee, String solution) {
        if (status == TicketStatus.RESOLVED && solution == null) {
            throw new TicketChangeRefusedException("Write the solution before you resolve the ticket.");
        }
        this.status = status;
        this.assignee = assignee;
        this.solution = solution;
    }

    /**
     * Returns the number people see, such as {@code TKT-1001}.
     *
     * @throws IllegalStateException if the ticket is not saved yet, because it has no number
     */
    public String getNumber() {
        if (id == null) {
            throw new IllegalStateException("The ticket gets its number when it is saved");
        }
        return "TKT-" + id;
    }

    public Long getId() {
        return id;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getSender() {
        return sender;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public AppUser getAssignee() {
        return assignee;
    }

    public String getSolution() {
        return solution;
    }

    public long getVersion() {
        return version;
    }
}
