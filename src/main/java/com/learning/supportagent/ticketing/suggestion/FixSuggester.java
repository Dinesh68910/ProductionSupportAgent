package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.agent.FixAdvisor;
import com.learning.supportagent.agent.SuggestedFix;
import com.learning.supportagent.knowledge.SimilarTicket;
import com.learning.supportagent.knowledge.SimilarTicketSearch;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.rules.InstructionDetector;
import com.learning.supportagent.ticketing.Ticket;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Suggests a fix in three steps, together called RAG (retrieval-augmented generation): find similar
 * solved tickets, put them into the prompt, and let the model write the suggestion.
 */
@Component
public class FixSuggester {

    /** With 5 old tickets, about 3000 tokens in English. The model can read 4096, including our prompt. */
    static final int MAX_PROBLEM_LENGTH = 3000;
    static final int MAX_OLD_PROBLEM_LENGTH = 800;
    static final int MAX_SOLUTION_LENGTH = 1000;

    private final SimilarTicketSearch search;
    private final InstructionDetector detector;
    private final FixAdvisor advisor;

    public FixSuggester(SimilarTicketSearch search, InstructionDetector detector, FixAdvisor advisor) {
        this.search = search;
        this.detector = detector;
        this.advisor = advisor;
    }

    /**
     * Suggests a fix for a ticket whose email was already checked by {@code EmailAnalyzer}.
     *
     * @param ticket the new ticket
     * @return the suggestion, or empty if no solved ticket is similar. The model is then not asked,
     *         because without an old solution it would invent one
     * @throws RuntimeException if a model does not answer, or its answer does not fit
     */
    public Optional<SuggestedFix> suggest(Ticket ticket) {
        String problem = TicketIndexer.textOf(ticket);
        List<Ticket> oldTickets = search.findSimilar(problem).stream()
                .map(SimilarTicket::ticket)
                .filter(this::looksHarmless)
                .toList();
        if (oldTickets.isEmpty()) {
            return Optional.empty();
        }
        String texts = oldTickets.stream().map(FixSuggester::describe).collect(Collectors.joining("\n\n"));
        return Optional.of(advisor.suggest(texts, shorten(problem, MAX_PROBLEM_LENGTH)));
    }

    /** An old email can contain orders to the AI as well, even if a person has solved its ticket. */
    private boolean looksHarmless(Ticket oldTicket) {
        return !detector.looksLikeInstructions(
                TicketIndexer.textOf(oldTicket) + "\n" + oldTicket.getSolution());
    }

    /** Writes an old ticket in the form that the example in the system prompt uses. */
    private static String describe(Ticket oldTicket) {
        return "Ticket " + oldTicket.getNumber()
                + "\nProblem: " + shorten(TicketIndexer.textOf(oldTicket), MAX_OLD_PROBLEM_LENGTH)
                + "\nSolution: " + shorten(oldTicket.getSolution(), MAX_SOLUTION_LENGTH);
    }

    private static String shorten(String text, int length) {
        return text.length() > length ? text.substring(0, length) : text;
    }
}
