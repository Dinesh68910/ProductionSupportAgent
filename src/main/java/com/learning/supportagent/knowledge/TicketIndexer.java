package com.learning.supportagent.knowledge;

import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.ticketing.Ticket;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/** Creates and saves the embeddings of solved tickets, so that the search can find them. */
@Service
public class TicketIndexer {

    /** Most tickets in one run. The next run continues with the others. */
    private static final Limit BATCH = Limit.of(100);

    private static final Logger log = LoggerFactory.getLogger(TicketIndexer.class);

    private final TextEmbedder embedder;
    private final TicketEmbeddingRepository embeddings;
    private final String model;

    public TicketIndexer(TextEmbedder embedder, TicketEmbeddingRepository embeddings,
                         AgentProperties properties) {
        this.embedder = embedder;
        this.embeddings = embeddings;
        this.model = properties.ai().embeddingModel();
    }

    /**
     * Embeds the resolved tickets that have no embedding yet. It stops at the first failure, because
     * the usual reason is that Ollama is off, and then the other tickets would fail too. What is
     * saved stays saved, and the next run tries the rest.
     *
     * <p>It has no {@code @Transactional} on purpose, like {@code AnalysisService.analyzeNext()}.
     */
    public void indexNew() {
        List<Ticket> tickets = embeddings.findTicketsToEmbed(model, BATCH);
        int saved = 0;
        for (Ticket ticket : tickets) {
            try {
                float[] numbers = embedder.embedDocument(textOf(ticket)).vector();
                embeddings.save(new TicketEmbedding(ticket.getId(), model, numbers));
                saved++;
            } catch (RuntimeException e) {
                log.warn("{} has no embedding yet, trying again later: {}", ticket.getNumber(), e.toString());
                break;
            }
        }
        if (saved > 0) {
            log.info("{} solved tickets can now be found by the search", saved);
        }
    }

    /** Tells whether every resolved ticket has its embedding, so that a search misses none. */
    public boolean isUpToDate() {
        return embeddings.findTicketsToEmbed(model, Limit.of(1)).isEmpty();
    }

    /**
     * The text that stands for a ticket: the problem, without the solution. A new email describes only
     * a problem, so it should be compared with problems.
     */
    public static String textOf(Ticket ticket) {
        return ticket.getSubject() + "\n" + ticket.getBody();
    }
}
