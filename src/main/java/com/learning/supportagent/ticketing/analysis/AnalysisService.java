package com.learning.supportagent.ticketing.analysis;

import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.agent.EmailAnalyzer;
import com.learning.supportagent.agent.TicketAnalysis;
import com.learning.supportagent.ticketing.Ticket;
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

/** Analyzes tickets with the AI and saves the results. Decides what happens when the AI fails. */
@Service
public class AnalysisService {

    static final String LOOKS_HARMFUL = "The email seems to give orders to the AI, so the AI did not read it.";
    static final String AI_FAILED = "The AI did not give a usable answer.";

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final EmailAnalyzer analyzer;
    private final SavedAnalysisRepository analyses;
    private final AgentProperties.Analysis settings;

    public AnalysisService(EmailAnalyzer analyzer, SavedAnalysisRepository analyses,
                           AgentProperties properties) {
        this.analyzer = analyzer;
        this.analyses = analyses;
        this.settings = properties.analysis();
    }

    /**
     * Analyzes the oldest waiting ticket, if there is one. This can take seconds or, with a hanging
     * model, minutes.
     *
     * <p>It has no {@code @Transactional} on purpose: that would keep a database connection busy
     * during the whole call to the model.
     */
    public void analyzeNext() {
        analyses.findWaitingTickets(Instant.now(), Limit.of(1)).forEach(this::analyze);
    }

    /** Returns the analysis of a ticket, or empty if the AI has not tried yet. */
    public Optional<SavedAnalysis> of(Ticket ticket) {
        return analyses.findById(ticket.getId());
    }

    /**
     * Returns the analyses of several tickets with one database query.
     *
     * @return the analyses by ticket id; tickets that the AI has not tried yet are missing
     */
    public Map<Long, SavedAnalysis> ofAll(Collection<Ticket> tickets) {
        List<Long> ids = tickets.stream().map(Ticket::getId).toList();
        return analyses.findAllById(ids).stream()
                .collect(Collectors.toMap(SavedAnalysis::getTicketId, Function.identity()));
    }

    /** Asks the AI once, and saves the answer or the failure. */
    private void analyze(Ticket ticket) {
        SavedAnalysis analysis = of(ticket).orElseGet(() -> new SavedAnalysis(ticket.getId()));
        try {
            Optional<TicketAnalysis> answer = analyzer.analyze(ticket.getSubject(), ticket.getBody());
            if (answer.isPresent()) {
                analysis.done(answer.get());
            } else {
                analysis.needsPerson(LOOKS_HARMFUL); // trying again would change nothing
            }
            // Inside "try": an answer that the database refuses is a failure of the AI as well.
            analyses.save(analysis);
            log.info("{}: {}", ticket.getNumber(), answer
                    .map(found -> "analyzed, " + found.category() + ", " + found.urgency())
                    .orElse("manual review, the email looks harmful"));
        } catch (RuntimeException e) {
            saveFailure(ticket, analysis, e);
        }
    }

    /** Plans another try, or gives the ticket to a person after the last one. */
    private void saveFailure(Ticket ticket, SavedAnalysis analysis, RuntimeException cause) {
        analysis.tryAgainAt(Instant.now().plus(settings.retryDelay()));
        if (analysis.getFailures() >= settings.maxTries()) {
            analysis.needsPerson(AI_FAILED);
        }
        analyses.save(analysis);
        log.warn("{} not analyzed, try {} of {}, now {}: {}", ticket.getNumber(), analysis.getFailures(),
                settings.maxTries(), analysis.getState(), cause.toString());
    }
}
