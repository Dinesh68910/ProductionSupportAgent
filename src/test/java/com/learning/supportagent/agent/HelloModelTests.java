package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;

/** Tests our code with a fake model: fast, always the same answer, and no Ollama needed. */
class HelloModelTests {

    /** Repeats the question, so the test sees what the model would have received. */
    private static class FakeModel implements ChatModel {

        @Override
        public ChatResponse doChat(ChatRequest request) {
            assertThat(request.messages()).hasSize(1);
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from("You sent: " + request.messages().get(0)))
                    .tokenUsage(new TokenUsage(12, 7))
                    .build();
        }
    }

    @Test
    void returnsAnswerWithTokensAndTime() {
        ModelAnswer answer = new HelloModel(new FakeModel()).ask("What is error 502?");

        assertThat(answer.text()).contains("What is error 502?");
        assertThat(answer.tokensIn()).isEqualTo(12);
        assertThat(answer.tokensOut()).isEqualTo(7);
        assertThat(answer.time()).isPositive();
    }
}
