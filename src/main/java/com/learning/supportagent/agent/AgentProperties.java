package com.learning.supportagent.agent;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Our settings from the {@code agent} section of {@code application.yml}.
 *
 * <p>Wrong values stop the application at startup, instead of causing strange AI results later.
 *
 * @param ai       which models to use, and how
 * @param analysis what happens when the AI cannot analyze a ticket
 * @param search   how similar tickets are chosen
 */
@ConfigurationProperties("agent")
public record AgentProperties(Ai ai, Analysis analysis, Search search) {

    /**
     * Settings for the AI models.
     *
     * @param baseUrl        address of Ollama
     * @param chatModel      model that writes text
     * @param embeddingModel model that turns text into numbers
     * @param temperature    randomness of the answers; 0 is the steadiest
     * @param timeout        longest time to wait for an answer
     */
    public record Ai(String baseUrl, String chatModel, String embeddingModel, double temperature,
                     Duration timeout) {

        /** Checks the values; Spring calls this when it creates the record. */
        public Ai {
            requireText(baseUrl, "agent.ai.base-url");
            requireText(chatModel, "agent.ai.chat-model");
            requireText(embeddingModel, "agent.ai.embedding-model");
            if (!(temperature >= 0 && temperature <= 2)) {
                throw new IllegalArgumentException("agent.ai.temperature must be between 0 and 2");
            }
            if (timeout == null || timeout.isZero() || timeout.isNegative()) {
                throw new IllegalArgumentException("agent.ai.timeout must be longer than 0");
            }
        }

        /** Fails with a clear message when a required setting is missing or blank. */
        private static void requireText(String value, String name) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(name + " must not be empty");
            }
        }
    }

    /**
     * Settings for the analysis of tickets in the background. The two other settings in this section,
     * {@code enabled} and {@code check-interval}, are read by {@code AnalysisJob}.
     *
     * @param maxTries   after this many failures, a person must read the email
     * @param retryDelay pause before the same ticket is tried again
     */
    public record Analysis(int maxTries, Duration retryDelay) {

        /** Checks the values; Spring calls this when it creates the record. */
        public Analysis {
            if (maxTries < 1) {
                throw new IllegalArgumentException("agent.analysis.max-tries must be at least 1");
            }
            if (retryDelay == null || retryDelay.isNegative()) {
                throw new IllegalArgumentException("agent.analysis.retry-delay must not be negative");
            }
        }
    }

    /**
     * Settings for the similar-ticket search.
     *
     * @param maxResults most tickets to return (top-K)
     * @param minScore   lowest similarity that counts as a match, from 0 to 1
     */
    public record Search(int maxResults, double minScore) {

        /** Checks the values; Spring calls this when it creates the record. */
        public Search {
            if (maxResults < 1) {
                throw new IllegalArgumentException("agent.search.max-results must be at least 1");
            }
            if (!(minScore >= 0 && minScore <= 1)) {
                throw new IllegalArgumentException("agent.search.min-score must be between 0 and 1");
            }
        }
    }
}
