package com.learning.supportagent.ticketing;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Saves and finds follow-up emails. */
public interface TicketMessageRepository extends JpaRepository<TicketMessage, Long> {

    /** Tells whether an email was already added to a ticket. */
    boolean existsByMessageId(String messageId);

    /** Returns the messages of one ticket, oldest first. */
    List<TicketMessage> findByTicketIdOrderById(Long ticketId);
}
