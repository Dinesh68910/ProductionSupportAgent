package com.learning.supportagent.ticketing.analysis;

import com.learning.supportagent.ticketing.Ticket;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Saves and finds the analyses, and finds the tickets that still need one. */
public interface SavedAnalysisRepository extends JpaRepository<SavedAnalysis, Long> {

    /**
     * Finds the tickets that the AI should analyze now, oldest first: those without an analysis, and
     * those whose waiting time after a failure is over. Resolved tickets need no analysis any more.
     *
     * @param now   the current time
     * @param limit how many tickets to return at most
     */
    @Query("""
            select ticket from Ticket ticket
            left join SavedAnalysis analysis on analysis.ticketId = ticket.id
            where ticket.status <> TicketStatus.RESOLVED
              and (analysis.ticketId is null
                   or (analysis.state = AnalysisState.WAITING and analysis.nextTryAt <= :now))
            order by ticket.id
            """)
    List<Ticket> findWaitingTickets(Instant now, Limit limit);
}
