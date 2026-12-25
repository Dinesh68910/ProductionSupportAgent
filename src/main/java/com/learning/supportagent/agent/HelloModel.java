package com.learning.supportagent.agent;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** Our first call to a model: one question, one answer. Emails are not involved yet. */
@Component
public class HelloModel {

    private final ChatModel model;

    public HelloModel(ChatModel model) {
        this.model = model;
    }

    /**
     * Sends a question to the model and waits for the whole answer. The model remembers nothing:
     * it sees only this one message.
     *
     * @param question text for the model
     * @throws RuntimeException if Ollama is off, the model is missing, or the answer takes too long
     */
    public ModelAnswer ask(String question) {
        long start = System.nanoTime();
        ChatResponse response = model.chat(UserMessage.from(question));
        Duration time = Duration.ofNanos(System.nanoTime() - start);
        return new ModelAnswer(response.aiMessage().text(),
                response.tokenUsage().inputTokenCount(),
                response.tokenUsage().outputTokenCount(),
                time);
    }
}
