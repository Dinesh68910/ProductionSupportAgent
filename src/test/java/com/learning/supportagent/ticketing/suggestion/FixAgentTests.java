package com.learning.supportagent.ticketing.suggestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.learning.supportagent.knowledge.SimilarTicket;
import com.learning.supportagent.ticketing.Ticket;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.Result;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Shows how the loop between model and tool works. The model is a fake, so this needs no Ollama. */
class FixAgentTests {

    private static final AiMessage WANTS_TO_SEARCH = AiMessage.from(ToolExecutionRequest.builder()
            .id("1").name("searchSolvedTickets").arguments("{\"problem\": \"error 502\"}").build());

    private final FixSuggester suggester = mock(FixSuggester.class);
    private final List<ChatRequest> requests = new ArrayList<>();

    /** Round 1: the model asks for the tool. Java runs it. Round 2: the model reads the result and answers. */
    @Test
    void runsToolAndSendsResultBackToTheModel() {
        Ticket old = mock(Ticket.class);
        when(old.getNumber()).thenReturn("TKT-924");
        when(old.getSubject()).thenReturn("Page down");
        when(old.getBody()).thenReturn("502");
        when(old.getSolution()).thenReturn("Deleted old logs");
        when(suggester.findOldTickets("error 502")).thenReturn(List.of(new SimilarTicket(old, 0.8)));

        Result<String> answer = agent(WANTS_TO_SEARCH, AiMessage.from("TKT-924: Check the logs."))
                .suggest("Customers see error 502");

        assertThat(answer.content()).isEqualTo("TKT-924: Check the logs.");
        assertThat(answer.toolExecutions()).hasSize(1);
        assertThat(requests).hasSize(2);
        assertThat(requests.get(0).toolSpecifications()).extracting(tool -> tool.name())
                .containsExactly("searchSolvedTickets");
        // The model has no memory: it gets the whole conversation again, now with the result of the tool.
        assertThat(requests.get(1).messages()).hasSize(4);
        assertThat(((ToolExecutionResultMessage) requests.get(1).messages().get(3)).text())
                .contains("Ticket TKT-924", "Solution: Deleted old logs");
    }

    /** Nothing forces the model to search. */
    @Test
    void modelMayAnswerWithoutSearching() {
        Result<String> answer = agent(AiMessage.from("Restart it.")).suggest("Error 502");

        assertThat(answer.toolExecutions()).isEmpty();
        assertThat(requests).hasSize(1);
    }

    @Test
    void stopsModelThatOnlySearches() {
        FixAgent agent = agent(WANTS_TO_SEARCH);

        assertThatThrownBy(() -> agent.suggest("Error 502")).hasMessageContaining("exceeded");
        verify(suggester, times(FixAgent.MAX_ROUNDS)).findOldTickets(any());
    }

    /** An agent with a model that gives these answers, one after the other; the last one repeats. */
    private FixAgent agent(AiMessage... answers) {
        return FixAgent.create(new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                requests.add(request);
                return ChatResponse.builder()
                        .aiMessage(answers[Math.min(requests.size(), answers.length) - 1]).build();
            }
        }, new TicketSearchTool(suggester));
    }
}
