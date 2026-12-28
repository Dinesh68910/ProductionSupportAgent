package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.agent.Category;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.rules.TeamRules;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketChangeRefusedException;
import com.learning.supportagent.ticketing.analysis.SavedAnalysisRepository;
import com.learning.supportagent.ticketing.login.AppUser;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gets a suggestion for each analyzed ticket and saves it. If there is none, the ticket goes to a team.
 */
@Service
public class SuggestionService {

    private static final Logger log = LoggerFactory.getLogger(SuggestionService.class);

    private final FixSuggester suggester;
    private final SavedSuggestionRepository suggestions;
    private final SavedAnalysisRepository analyses;
    private final TicketIndexer indexer;
    private final TeamRules teams;
    private final AgentProperties.Analysis settings;

    public SuggestionService(FixSuggester suggester, SavedSuggestionRepository suggestions,
                             SavedAnalysisRepository analyses, TicketIndexer indexer, TeamRules teams,
                             AgentProperties properties) {
        this.suggester = suggester;
        this.suggestions = suggestions;
        this.analyses = analyses;
        this.indexer = indexer;
        this.teams = teams;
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

    /** Returns the suggestion or the team of a ticket, or empty if the ticket still waits for it. */
    public Optional<SavedSuggestion> of(Ticket ticket) {
        return suggestions.findById(ticket.getId());
    }

    /**
     * Returns the suggestions of several tickets with one database query.
     *
     * @return the suggestions by ticket id; tickets that still wait are missing
     */
    public Map<Long, SavedSuggestion> ofAll(Collection<Ticket> tickets) {
        List<Long> ids = tickets.stream().map(Ticket::getId).toList();
        return suggestions.findAllById(ids).stream()
                .collect(Collectors.toMap(SavedSuggestion::getTicketId, Function.identity()));
    }

    /**
     * Saves what an admin decided about the suggested fix. After a rejection, the ticket goes to the team
     * of its category. Nothing else happens: no system is changed, and the ticket keeps its status.
     *
     * @param ticket   the ticket with the suggestion
     * @param decision approved or rejected
     * @param person   the admin who decided
     * @throws TicketChangeRefusedException if there is no fix, or somebody has already decided
     */
    @Transactional
    public void decide(Ticket ticket, Decision decision, AppUser person) {
        SavedSuggestion suggestion = suggestions.findByTicketId(ticket.getId()).orElseThrow(
                () -> new TicketChangeRefusedException("There is no suggested fix to decide about."));
        suggestion.decide(decision, person, teamOf(ticket));
        log.info("{}: fix {} by user {}", ticket.getNumber(), decision, person.getId());
    }

    /** Returns the fix of a ticket if an admin has approved it. It is a draft for the solution. */
    public Optional<String> approvedFix(Ticket ticket) {
        return of(ticket)
                .filter(suggestion -> suggestion.getDecision() == Decision.APPROVED)
                .map(SavedSuggestion::getFix);
    }

    /**
     * Tells whether a solution is only the text of the AI, without any change. Such a text says what to
     * check, not what was done. Later searches would find it, and the AI would learn from its own guess.
     *
     * @param solution what the admin typed; may be null
     */
    public boolean isOnlyTheFix(Ticket ticket, String solution) {
        return solution != null && of(ticket)
                .map(SavedSuggestion::getFix)
                .filter(fix -> inOneLine(fix).equals(inOneLine(solution)))
                .isPresent();
    }

    /** Browsers send line breaks in another form, so all white space counts as one space. */
    private static String inOneLine(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    /** Finds the team for the category that the AI chose in the analysis. */
    private String teamOf(Ticket ticket) {
        return teams.teamFor(analyses.findById(ticket.getId()).orElseThrow().getCategory());
    }

    /** Asks for a suggestion once, and saves the fix, the team or the failure. */
    private void suggest(Ticket ticket) {
        SavedSuggestion suggestion = of(ticket).orElseGet(() -> new SavedSuggestion(ticket.getId()));
        Category category = analyses.findById(ticket.getId()).orElseThrow().getCategory();
        String team = teamOf(ticket);
        try {
            // OTHER, such as a "thank you", has nothing to fix. With the AI, it got a repair suggestion.
            Optional<Suggestion> answer = category == Category.OTHER
                    ? Optional.empty() : suggester.suggest(ticket);
            answer.ifPresentOrElse(suggestion::suggested, () -> suggestion.noMatch(team));
            // Inside "try": an answer that the database refuses is a failure of the AI as well.
            suggestions.save(suggestion);
            log.info("{}: {}", ticket.getNumber(), answer
                    .map(found -> "fix suggested from " + found.source().ticket().getNumber())
                    .orElse("no fix to suggest, given to " + team));
        } catch (RuntimeException e) {
            saveFailure(ticket, suggestion, team, e);
        }
    }

    /** Plans another try, or gives the ticket to the team after the last one. */
    private void saveFailure(Ticket ticket, SavedSuggestion suggestion, String team, RuntimeException cause) {
        suggestion.tryAgainAt(Instant.now().plus(settings.retryDelay()));
        if (suggestion.getFailures() >= settings.maxTries()) {
            suggestion.giveUp(team);
        }
        suggestions.save(suggestion);
        log.warn("{} has no suggestion, try {} of {}, now {}: {}", ticket.getNumber(),
                suggestion.getFailures(), settings.maxTries(), suggestion.getState(), cause.toString());
    }
}
