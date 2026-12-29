package com.learning.supportagent.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.chat.ChatAnswer.Source;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatHistoryTests {

    private final ChatHistory history = new ChatHistory();

    @Test
    void keepsOnlyTheLastQuestions() {
        for (int i = 1; i <= ChatHistory.MAX_LENGTH + 1; i++) {
            history.add("Question " + i, new ChatAnswer("Answer", List.of(), List.of(), Source.DATABASE));
        }

        assertThat(history.all()).hasSize(ChatHistory.MAX_LENGTH);
        assertThat(history.all().get(0).question()).isEqualTo("Question 2");
        history.clear();
        assertThat(history.all()).isEmpty();
    }
}
