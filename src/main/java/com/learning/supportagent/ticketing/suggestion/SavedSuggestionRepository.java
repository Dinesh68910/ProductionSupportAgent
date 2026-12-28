package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.ticketing.Ticket;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Saves and finds the suggestions, and finds the tickets that still need one. */
public interface SavedSuggestionRepository extends JpaRepository<SavedSuggestion, Long> {

    /**
     * Finds the tickets that need a suggestion now, oldest first. The analysis must be done: this way a
     * harmful email, which goes to manual review, never gets here. The category OTHER, such as a
     * "thank you", has nothing to fix.
     *
     * @param now   the current time
     * @param limit how many tickets to return at most
     */
    @Query("""
            select ticket from Ticket ticket
            join SavedAnalysis analysis on analysis.ticketId = ticket.id
            left join SavedSuggestion suggestion on suggestion.ticketId = ticket.id
            where ticket.status <> TicketStatus.RESOLVED
              and analysis.state = AnalysisState.DONE
              and analysis.category <> Category.OTHER
              and (suggestion.ticketId is null
                   or (suggestion.state = SuggestionState.WAITING and suggestion.nextTryAt <= :now))
            order by ticket.id
            """)
    List<Ticket> findWaitingTickets(Instant now, Limit limit);
}
