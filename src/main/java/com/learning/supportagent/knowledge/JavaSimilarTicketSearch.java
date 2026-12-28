package com.learning.supportagent.knowledge;

import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketRepository;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.CosineSimilarity;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Reads all embeddings from PostgreSQL and compares them in Java. */
@Service
public class JavaSimilarTicketSearch implements SimilarTicketSearch {

    private final TextEmbedder embedder;
    private final TicketEmbeddingRepository embeddings;
    private final TicketRepository tickets;
    private final String model;
    private final AgentProperties.Search settings;

    public JavaSimilarTicketSearch(TextEmbedder embedder, TicketEmbeddingRepository embeddings,
                                   TicketRepository tickets, AgentProperties properties) {
        this.embedder = embedder;
        this.embeddings = embeddings;
        this.tickets = tickets;
        this.model = properties.ai().embeddingModel();
        this.settings = properties.search();
    }

    /** The id of a ticket and how similar it is. */
    private record Match(Long ticketId, double score) {
    }

    @Override
    public List<SimilarTicket> findSimilar(String problem) {
        Embedding wanted = embedder.embedQuery(problem);
        List<Match> best = embeddings.findSearchable(model).stream()
                .map(saved -> new Match(saved.getTicketId(),
                        CosineSimilarity.between(wanted, Embedding.from(saved.getEmbedding()))))
                .filter(match -> match.score() >= settings.minScore())
                .sorted(Comparator.comparingDouble(Match::score).reversed())
                .limit(settings.maxResults())
                .toList();
        return withTickets(best);
    }

    /** Reads the few tickets that were found, with one query, and keeps the order of the matches. */
    private List<SimilarTicket> withTickets(List<Match> matches) {
        List<Long> ids = matches.stream().map(Match::ticketId).toList();
        Map<Long, Ticket> found = tickets.findAllById(ids).stream()
                .collect(Collectors.toMap(Ticket::getId, Function.identity()));
        return matches.stream()
                .filter(match -> found.containsKey(match.ticketId())) // deleted a moment ago
                .map(match -> new SimilarTicket(found.get(match.ticketId()), match.score()))
                .toList();
    }
}
