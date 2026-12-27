package com.learning.supportagent.ticketing.analysis;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Starts the analysis on a timer, separately from reading emails. Emails are therefore read and
 * answered at once, even when the AI is slow or off.
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty("agent.analysis.enabled")
public class AnalysisJob {

    private final AnalysisService service;

    public AnalysisJob(AnalysisService service) {
        this.service = service;
    }

    /**
     * Analyzes one ticket. The waiting time starts when the ticket before is finished, so the model
     * never gets two emails at once. If something fails, Spring logs it and the timer goes on.
     */
    @Scheduled(fixedDelayString = "${agent.analysis.check-interval}")
    void analyzeNextTicket() {
        service.analyzeNext();
    }
}
