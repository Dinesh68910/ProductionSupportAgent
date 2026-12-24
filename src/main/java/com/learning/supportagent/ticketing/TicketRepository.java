package com.learning.supportagent.ticketing;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Saves and finds tickets. Spring Data writes the code of this interface at startup,
 * including {@code save}, {@code findById} and {@code findAll}.
 */
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    /**
     * Tells whether an email already has a ticket. Spring Data builds the SQL from the method name.
     *
     * @param messageId ID of the email
     */
    boolean existsByMessageId(String messageId);
}
