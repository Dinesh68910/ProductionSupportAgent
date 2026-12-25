package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.output.OutputParsingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks what our AI Service sends to the model, and how it reads the answer. The model is a fake. */
class EmailAnalystTests {

    private static class FakeModel implements ChatModel {

        private String answer = """
                {"category": "OUTAGE", "urgency": "HIGH", "error": "502", "summary": "Payments fail."}""";
        private ChatRequest received;

        @Override
        public ChatResponse doChat(ChatRequest request) {
            received = request;
            return ChatResponse.builder().aiMessage(AiMessage.from(answer)).build();
        }
    }

    private final FakeModel model = new FakeModel();
    private final EmailAnalyst analyst = new ChatModelConfig().emailAnalyst(model);

    /** The instructions and the email travel in two separate messages. */
    @Test
    void sendsInstructionsAndEmailSeparately() {
        analyst.analyze("Payment page down", "Error 502 since 10:15");

        assertThat(model.received.messages()).hasSize(2);
        assertThat(systemPrompt()).contains("production support team").doesNotContain("502");
        assertThat(userPrompt()).contains("Subject: Payment page down", "Error 502 since 10:15")
                .contains("<email>", "</email>")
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

    /** The JSON text of the model becomes a Java object. */
    @Test
    void turnsAnswerIntoRecord() {
        assertThat(analyst.analyze("Payment page down", "x"))
                .isEqualTo(new TicketAnalysis(Category.OUTAGE, Urgency.HIGH, "502", "Payments fail."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"none", "None ", ""})
    void readsNoneAsEmptyError(String error) {
        model.answer = """
                {"category": "QUESTION", "urgency": "LOW", "error": "%s", "summary": "Export?"}"""
                .formatted(error);

        assertThat(analyst.analyze("Question", "x").error()).isEmpty();
    }

    /** Text, an invented category, a missing field, an empty summary, and an answer that was cut off. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Sorry, I cannot help with that.",
            "{\"category\": \"SERVER\", \"urgency\": \"HIGH\", \"error\": \"\", \"summary\": \"x\"}",
            "{\"category\": \"DATA\", \"error\": \"\", \"summary\": \"x\"}",
            "{\"category\": \"DATA\", \"urgency\": \"LOW\", \"error\": \"\", \"summary\": \" \"}",
            "{\"category\": \"DATA\", \"urg"})
    void refusesAnswerThatDoesNotFit(String answer) {
        model.answer = answer;

        assertThatThrownBy(() -> analyst.analyze("Report", "x")).isInstanceOf(OutputParsingException.class);
    }

    /** A value that the prompt does not explain would never be used correctly. */
    @Test
    void explainsEveryValueInPrompt() {
        analyst.analyze("x", "x");

        for (Category category : Category.values()) {
            assertThat(systemPrompt()).contains("- " + category + ": ");
        }
        for (Urgency urgency : Urgency.values()) {
            assertThat(systemPrompt()).contains("- " + urgency + ": ");
        }
    }

    private String systemPrompt() {
        return ((SystemMessage) model.received.messages().get(0)).text();
    }

    private String userPrompt() {
        return ((UserMessage) model.received.messages().get(1)).singleText();
    }
}
