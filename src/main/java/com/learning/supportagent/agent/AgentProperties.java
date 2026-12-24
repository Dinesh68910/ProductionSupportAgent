package com.learning.supportagent.agent;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Our settings from the {@code agent} section of {@code application.yml}.
 *
 * <p>Wrong values stop the application at startup, instead of causing strange AI results later.
 *
 * @param ai     which models to use, and how
 * @param search how similar tickets are chosen
 */
@ConfigurationProperties("agent")
public record AgentProperties(Ai ai, Search search) {

    /**
     * Settings for the AI models.
     *
     * @param baseUrl        address of Ollama
     * @param chatModel      model that writes text
     * @param embeddingModel model that turns text into numbers
     * @param temperature    randomness of the answers; 0 is the steadiest
     */
    public record Ai(String baseUrl, String chatModel, String embeddingModel, double temperature) {

        /** Checks the values; Spring calls this when it creates the record. */
        public Ai {
            requireText(baseUrl, "agent.ai.base-url");
            requireText(chatModel, "agent.ai.chat-model");
            requireText(embeddingModel, "agent.ai.embedding-model");
            if (!(temperature >= 0 && temperature <= 2)) {
                throw new IllegalArgumentException("agent.ai.temperature must be between 0 and 2");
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
