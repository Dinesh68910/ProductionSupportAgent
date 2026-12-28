package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.agent.FixAdvisor;
import com.learning.supportagent.agent.SuggestedFix;
import com.learning.supportagent.knowledge.SimilarTicket;
import com.learning.supportagent.knowledge.SimilarTicketSearch;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.rules.InstructionDetector;
import com.learning.supportagent.ticketing.Ticket;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Suggests a fix in three steps, together called RAG (retrieval-augmented generation): find similar
 * solved tickets, put them into the prompt, and let the model write the suggestion. Then Java checks
 * that the model used one of these tickets.
 */
@Component
public class FixSuggester {

    /** With 5 old tickets, about 3000 tokens in English. The model can read 4096, including our prompt. */
    static final int MAX_PROBLEM_LENGTH = 3000;
    static final int MAX_OLD_PROBLEM_LENGTH = 800;
    static final int MAX_SOLUTION_LENGTH = 1000;

    /** Finds the number also in "Ticket tkt-924". */
    private static final Pattern TICKET_NUMBER =
            Pattern.compile("\\bTKT-\\d+\\b", Pattern.CASE_INSENSITIVE);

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
     * @throws RuntimeException if a model does not answer, its answer does not fit, or it names a ticket
     *         that it was not given
     */
    public Optional<Suggestion> suggest(Ticket ticket) {
        String problem = TicketIndexer.textOf(ticket);
        List<SimilarTicket> oldTickets = findOldTickets(problem);
        if (oldTickets.isEmpty()) {
            return Optional.empty();
        }
        SuggestedFix answer = advisor.suggest(describe(oldTickets), prepare(problem, MAX_PROBLEM_LENGTH));
        return Optional.of(new Suggestion(checkSource(answer.ticket(), oldTickets), answer.fix()));
    }

    /** Finds the similar solved tickets that the model may read, best first. */
    List<SimilarTicket> findOldTickets(String problem) {
        return search.findSimilar(problem).stream()
                .filter(found -> looksHarmless(found.ticket()))
                .toList();
    }

    /**
     * Checks that the model names exactly one ticket, and that this ticket was in the prompt. A model can
     * invent a number, or take one from the text of an email. The text of the fix is not checked.
     *
     * @param named what the model wrote as its source, such as {@code TKT-924} or {@code Ticket tkt-924}
     * @param given the old tickets that were in the prompt
     * @return the old ticket that the model used
     * @throws IllegalStateException if the source is not one of the given tickets
     */
    private static SimilarTicket checkSource(String named, List<SimilarTicket> given) {
        List<String> numbers = TICKET_NUMBER.matcher(named).results()
                .map(match -> match.group().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        List<String> allowed = given.stream().map(found -> found.ticket().getNumber()).toList();
        if (numbers.size() != 1 || !allowed.contains(numbers.get(0))) {
            // Only the numbers: the rest of the answer can contain anything and does not belong in the log.
            throw new IllegalStateException(
                    "The model named " + numbers + " as its source, but it was given " + allowed);
        }
        return given.get(allowed.indexOf(numbers.get(0)));
    }

    /** An old email can contain orders to the AI as well, even if a person has solved its ticket. */
    private boolean looksHarmless(Ticket oldTicket) {
        return !detector.looksLikeInstructions(
                TicketIndexer.textOf(oldTicket) + "\n" + oldTicket.getSolution());
    }

    /** Writes the old tickets as text for the model. */
    static String describe(List<SimilarTicket> oldTickets) {
        return oldTickets.stream().map(found -> describe(found.ticket())).collect(Collectors.joining("\n\n"));
    }

    /** Writes an old ticket in the form that the example in the system prompt uses. */
    private static String describe(Ticket oldTicket) {
        return "Ticket " + oldTicket.getNumber()
                + "\nProblem: " + prepare(TicketIndexer.textOf(oldTicket), MAX_OLD_PROBLEM_LENGTH)
                + "\nSolution: " + prepare(oldTicket.getSolution(), MAX_SOLUTION_LENGTH);
    }

    /**
     * Cuts a long text, and hides the ticket numbers in it. An email such as "same problem as TKT-777"
     * otherwise makes the model name TKT-777 as its source.
     */
    static String prepare(String text, int length) {
        String shortText = text.length() > length ? text.substring(0, length) : text;
        return TICKET_NUMBER.matcher(shortText).replaceAll("another ticket");
    }
}
