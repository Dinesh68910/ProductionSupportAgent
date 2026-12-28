package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.agent.SuggestedFix;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.ticketing.Ticket;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/** Gets a suggestion for each analyzed ticket and saves it. Decides what happens when the AI fails. */
@Service
public class SuggestionService {

    private static final Logger log = LoggerFactory.getLogger(SuggestionService.class);

    private final FixSuggester suggester;
    private final SavedSuggestionRepository suggestions;
    private final TicketIndexer indexer;
    private final AgentProperties.Analysis settings;

    public SuggestionService(FixSuggester suggester, SavedSuggestionRepository suggestions,
                             TicketIndexer indexer, AgentProperties properties) {
        this.suggester = suggester;
        this.suggestions = suggestions;
        this.indexer = indexer;
        this.settings = properties.analysis(); // the same tries and pauses as for the analysis
    }

    /**
     * Handles the oldest waiting ticket, if there is one. It waits while solved tickets have no
     * embedding yet: the search would miss them, and "no match" would be saved by mistake.
     *
     * <p>It has no {@code @Transactional} on purpose, like {@code AnalysisService.analyzeNext()}.
     */
    public void suggestNext() {
        if (indexer.isUpToDate()) {
            suggestions.findWaitingTickets(Instant.now(), Limit.of(1)).forEach(this::suggest);
        }
    }

    /** Asks for a suggestion once, and saves the result or the failure. */
    private void suggest(Ticket ticket) {
        SavedSuggestion suggestion = suggestions.findById(ticket.getId())
                .orElseGet(() -> new SavedSuggestion(ticket.getId()));
        try {
            Optional<SuggestedFix> answer = suggester.suggest(ticket);
            answer.ifPresentOrElse(suggestion::suggested, suggestion::noMatch);
            // Inside "try": an answer that the database refuses is a failure of the AI as well.
            suggestions.save(suggestion);
            log.info("{}: {}", ticket.getNumber(), answer
                    .map(found -> "fix suggested from " + found.ticket())
                    .orElse("no similar solved ticket"));
        } catch (RuntimeException e) {
            saveFailure(ticket, suggestion, e);
        }
    }

    /** Plans another try, or gives up after the last one. */
    private void saveFailure(Ticket ticket, SavedSuggestion suggestion, RuntimeException cause) {
        suggestion.tryAgainAt(Instant.now().plus(settings.retryDelay()));
        if (suggestion.getFailures() >= settings.maxTries()) {
            suggestion.giveUp();
        }
        suggestions.save(suggestion);
        log.warn("{} has no suggestion, try {} of {}, now {}: {}", ticket.getNumber(),
                suggestion.getFailures(), settings.maxTries(), suggestion.getState(), cause.toString());
    }
}
