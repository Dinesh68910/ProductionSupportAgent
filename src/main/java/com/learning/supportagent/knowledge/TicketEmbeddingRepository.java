package com.learning.supportagent.knowledge;

import com.learning.supportagent.ticketing.Ticket;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Saves the embeddings, and finds the solved tickets that still need one. */
public interface TicketEmbeddingRepository extends JpaRepository<TicketEmbedding, Long> {

    /**
     * Finds resolved tickets without an embedding of this model, oldest first. After a change of the
     * model, these are all resolved tickets again.
     *
     * @param model name of the embedding model in use
     * @param limit how many tickets to return at most
     */
    @Query("""
            select ticket from Ticket ticket
            where ticket.status = TicketStatus.RESOLVED
              and not exists (select 1 from TicketEmbedding saved
                              where saved.ticketId = ticket.id and saved.model = :model)
            order by ticket.id
            """)
    List<Ticket> findTicketsToEmbed(String model, Limit limit);

    /**
     * Returns the embeddings that a search may compare: made by this model, and the ticket is still
     * resolved.
     *
     * @param model name of the embedding model in use
     */
    @Query("""
            select saved from TicketEmbedding saved
            join Ticket ticket on ticket.id = saved.ticketId
            where saved.model = :model and ticket.status = TicketStatus.RESOLVED
            """)
    List<TicketEmbedding> findSearchable(String model);
}
