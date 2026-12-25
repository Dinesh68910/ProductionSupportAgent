package com.learning.supportagent.ticketing;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One follow-up email of a ticket. Each object is one row of {@code ticket_messages}. */
@Entity
@Table(name = "ticket_messages")
public class TicketMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The ticket this message belongs to. */
    private Long ticketId;

    /** The ID of the follow-up email. */
    private String messageId;

    private String sender;
    private String body;
    private Instant createdAt;

    /** Only for JPA. */
    protected TicketMessage() {
    }

    /**
     * Creates a message with the current time. It is not saved yet.
     *
     * @param ticketId  id of the ticket, such as 1001
     * @param messageId ID of the follow-up email
     * @param sender    email address of the sender
     * @param body      clean text of the email
     */
    public TicketMessage(Long ticketId, String messageId, String sender, String body) {
        this.ticketId = ticketId;
        this.messageId = messageId;
        this.sender = sender;
        this.body = body;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getSender() {
        return sender;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
