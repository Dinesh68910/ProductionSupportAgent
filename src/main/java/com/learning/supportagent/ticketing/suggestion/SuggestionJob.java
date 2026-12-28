package com.learning.supportagent.ticketing.suggestion;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Starts the {@link SuggestionService} on a timer, separately from emails and analysis. */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty("agent.suggestion.enabled")
public class SuggestionJob {

    private final SuggestionService service;

    public SuggestionJob(SuggestionService service) {
        this.service = service;
    }

    /** Handles one ticket. The waiting time starts when the ticket before is finished. */
    @Scheduled(fixedDelayString = "${agent.suggestion.check-interval}")
    void suggestForNextTicket() {
        service.suggestNext();
    }
}
