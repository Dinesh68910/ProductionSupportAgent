package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.ticketing.Ticket;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Saves and finds the suggestions, and finds the tickets that still need one. */
public interface SavedSuggestionRepository extends JpaRepository<SavedSuggestion, Long> {

    /**
     * Reads a suggestion and locks its row until the transaction ends. If two admins decide at the same
     * moment, the second one waits here, and then sees the decision of the first.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SavedSuggestion> findByTicketId(Long ticketId);

    /**
     * Finds the tickets that need a suggestion now, oldest first. The analysis must be done: this way a
     * harmful email, which goes to manual review, never gets here.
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
              and (suggestion.ticketId is null
                   or (suggestion.state = SuggestionState.WAITING and suggestion.nextTryAt <= :now))
            order by ticket.id
            """)
    List<Ticket> findWaitingTickets(Instant now, Limit limit);
}
