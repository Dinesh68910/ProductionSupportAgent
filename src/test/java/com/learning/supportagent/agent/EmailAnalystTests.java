package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import org.junit.jupiter.api.Test;

/** Checks what our AI Service sends to the model. A fake model keeps the messages for us. */
class EmailAnalystTests {

    private static class FakeModel implements ChatModel {

        private ChatRequest received;

        @Override
        public ChatResponse doChat(ChatRequest request) {
            received = request;
            return ChatResponse.builder().aiMessage(AiMessage.from("Category: Test")).build();
        }
    }

    private final FakeModel model = new FakeModel();
    private final EmailAnalyst analyst = new ChatModelConfig().emailAnalyst(model);

    /** The instructions and the email travel in two separate messages. */
    @Test
    void sendsInstructionsAndEmailSeparately() {
        assertThat(analyst.analyze("Payment page down", "Error 502 since 10:15"))
                .isEqualTo("Category: Test");

        assertThat(model.received.messages()).hasSize(2);
        assertThat(systemPrompt()).contains("production support team").doesNotContain("502");
        assertThat(userPrompt()).contains("Subject: Payment page down", "Error 502 since 10:15")
                .doesNotContain("{{");
    }

    /** Each call stands alone: nothing of the first email is sent with the second one. */
    @Test
    void remembersNothingBetweenEmails() {
        analyst.analyze("First", "first body");
        analyst.analyze("Second", "second body");

        assertThat(model.received.messages()).hasSize(2);
        assertThat(userPrompt()).contains("second body").doesNotContain("first body");
    }

    /** Placeholders and other special characters inside an email stay ordinary text. */
    @Test
    void doesNotFillPlaceholdersInsideEmail() {
        analyst.analyze("Login", "Our template shows {{subject}} and costs $1");

        assertThat(userPrompt()).contains("Our template shows {{subject}} and costs $1");
    }

    @Test
    void acceptsEmptyEmail() {
        analyst.analyze("", "");

        assertThat(userPrompt()).contains("Subject:");
    }

    private String systemPrompt() {
        return ((SystemMessage) model.received.messages().get(0)).text();
    }

    private String userPrompt() {
        return ((UserMessage) model.received.messages().get(1)).singleText();
    }
}
