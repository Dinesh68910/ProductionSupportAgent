package com.learning.supportagent.ticketing;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /**
     * Finds the newest ticket of one person that was created by one of these emails.
     *
     * @param messageIds IDs of the emails in a conversation
     * @param sender     email address; upper and lower case do not matter
     */
    Optional<Ticket> findFirstByMessageIdInAndSenderIgnoreCaseOrderByIdDesc(
            List<String> messageIds, String sender);

    /** Counts the tickets of one person that were created after a moment. */
    long countBySenderIgnoreCaseAndCreatedAtAfter(String sender, Instant moment);

    /**
     * Returns one page of the tickets with this status.
     *
     * @param page which page, how many tickets on it, and in which order
     */
    Page<Ticket> findByStatus(TicketStatus status, Pageable page);

    /** Counts the tickets with this status. */
    long countByStatus(TicketStatus status);
}
