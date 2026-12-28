package com.learning.supportagent.knowledge;

import com.learning.supportagent.agent.AgentProperties;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connects the application to the embedding model in Ollama. */
@Configuration
public class EmbeddingModelConfig {

    /**
     * Creates the connection. Nothing is sent yet, so the app also starts when Ollama is off.
     *
     * <p>This is a second model next to the chat model. It cannot write text; it only turns text into
     * numbers.
     */
    @Bean
    EmbeddingModel embeddingModel(AgentProperties properties) {
        AgentProperties.Ai ai = properties.ai();
        return OllamaEmbeddingModel.builder()
                .baseUrl(ai.baseUrl())
                .modelName(ai.embeddingModel())
                .timeout(ai.timeout())
                .maxRetries(0) // one try only, as for the chat model
                .build();
    }
}
