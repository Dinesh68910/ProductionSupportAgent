package com.learning.supportagent.knowledge;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Starts the {@link TicketIndexer} on a timer, so nobody has to wait for the embedding model. */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty("agent.index.enabled")
public class IndexJob {

    private final TicketIndexer indexer;

    public IndexJob(TicketIndexer indexer) {
        this.indexer = indexer;
    }

    /** Looks for newly solved tickets. The waiting time starts when the run before is finished. */
    @Scheduled(fixedDelayString = "${agent.index.check-interval}")
    void indexNewTickets() {
        indexer.indexNew();
    }
}
