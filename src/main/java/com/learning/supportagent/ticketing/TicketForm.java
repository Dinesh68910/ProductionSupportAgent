package com.learning.supportagent.ticketing;

/**
 * What an admin sends from the details page.
 *
 * @param version    version of the ticket when the page was opened
 * @param status     chosen status
 * @param assigneeId id of the chosen user, or null for nobody
 * @param solution   how the problem was solved; may be empty
 */
public record TicketForm(long version, TicketStatus status, Long assigneeId, String solution) {

    /** Fills the form with the current values of a ticket. */
    static TicketForm of(Ticket ticket) {
        return new TicketForm(ticket.getVersion(), ticket.getStatus(),
                ticket.getAssignee() == null ? null : ticket.getAssignee().getId(),
                ticket.getSolution());
    }
}
