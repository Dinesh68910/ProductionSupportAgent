package com.learning.supportagent.agent;

import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.service.AiServices;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connects the application to the chat model in Ollama, and creates the AI Services that use it. */
@Configuration
public class ChatModelConfig {

    /**
     * Creates the connection. Nothing is sent yet, so the app also starts when Ollama is off.
     *
     * <p>The rest of our code only sees the interface {@link ChatModel}. Another model, or another
     * company's AI, therefore needs a change only here.
     */
    @Bean
    ChatModel chatModel(AgentProperties properties) {
        AgentProperties.Ai ai = properties.ai();
        return OllamaChatModel.builder()
                .baseUrl(ai.baseUrl())
                .modelName(ai.chatModel())
                .temperature(ai.temperature())
                .timeout(ai.timeout())
                .maxRetries(0) // one try only; our services decide when to try again
                // A model can repeat itself for ever. Our answers need about 60 to 100 tokens.
                .numPredict(300)
                // Send the fields of our record along, so Ollama allows only answers that fit.
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .build();
    }

    /** Lets LangChain4j write the class behind {@link EmailAnalyst}. It keeps no memory between calls. */
    @Bean
    EmailAnalyst emailAnalyst(ChatModel model) {
        return AiServices.create(EmailAnalyst.class, model);
    }

    /** The same for {@link FixAdvisor}. */
    @Bean
    FixAdvisor fixAdvisor(ChatModel model) {
        return AiServices.create(FixAdvisor.class, model);
    }
}
