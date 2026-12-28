package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketForm;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.TicketService;
import com.learning.supportagent.ticketing.TicketStatus;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

/**
 * Tests which tickets are found, with embeddings of only 2 numbers. The search is always the arrow
 * (1, 0), so the first number of a ticket with length 1 is also its score. Changes are undone.
 */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, TicketService.class})
class JavaSimilarTicketSearchTests {

    @Autowired
    private TicketEmbeddingRepository embeddings;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private TestEntityManager entityManager;

    private final EmbeddingModel model = mock(EmbeddingModel.class);

    @BeforeEach
    void answerWithArrow() {
        when(model.embed("search_query: error 502"))
                .thenReturn(Response.from(Embedding.from(new float[] {1, 0})));
    }

    @Test
    void returnsBestFirstWithSolution() {
        solved("Good", 0.8f, 0.6f);
        solved("Best", 1, 0);
        solved("Too different", 0.6f, 0.8f);

        List<SimilarTicket> found = search(5, 0.7);

        assertThat(found).extracting(match -> match.ticket().getSubject()).containsExactly("Best", "Good");
        assertThat(found.get(0).score()).isCloseTo(1, within(0.001));
        assertThat(found.get(1).score()).isCloseTo(0.8, within(0.001));
        assertThat(found.get(0).ticket().getSolution()).isEqualTo("Restarted it");
    }

    @Test
    void returnsNotMoreThanAllowed() {
        solved("Good", 0.8f, 0.6f);
        solved("Best", 1, 0);

        assertThat(search(1, 0.7)).extracting(match -> match.ticket().getSubject()).containsExactly("Best");
    }

    @Test
    void returnsNothingWhenNothingIsSimilar() {
        assertThat(search(5, 0.7)).isEmpty();

        solved("Too different", 0, 1);

        assertThat(search(5, 0.7)).isEmpty();
    }

    /** A ticket that was opened again has no solution that works. */
    @Test
    void ignoresTicketsThatWereOpenedAgain() {
        Ticket ticket = solved("Best", 1, 0);
        ticketService.update(ticket.getId(),
                new TicketForm(ticket.getVersion(), TicketStatus.IN_PROGRESS, null, "Restarted it"));
        entityManager.flush();

        assertThat(search(5, 0.7)).isEmpty();
    }

    @Test
    void ignoresNumbersOfAnotherModel() {
        Ticket ticket = solved("Best", 1, 0);
        embeddings.saveAndFlush(new TicketEmbedding(ticket.getId(), "old-model", new float[] {1, 0}));

        assertThat(search(5, 0.7)).isEmpty();
    }

    /** "Nothing found" and "could not search" must stay different, so the error is not hidden. */
    @Test
    void failsWhenModelIsOff() {
        when(model.embed("search_query: error 502")).thenThrow(new RuntimeException("Ollama is off"));

        assertThatThrownBy(() -> search(5, 0.7)).hasMessage("Ollama is off");
    }

    private List<SimilarTicket> search(int maxResults, double minScore) {
        AgentProperties settings = new AgentProperties(
                new AgentProperties.Ai("http://localhost", "chat", "model-a", 0, Duration.ofSeconds(1)),
                null, new AgentProperties.Search(maxResults, minScore));
        return new JavaSimilarTicketSearch(new TextEmbedder(model), embeddings, tickets, settings)
                .findSimilar("error 502");
    }

    private Ticket solved(String subject, float... numbers) {
        Ticket ticket = ticketService.create("<" + subject + "@example.com>", "asha@example.com", subject, "x");
        ticketService.update(ticket.getId(), new TicketForm(0, TicketStatus.RESOLVED, null, "Restarted it"));
        entityManager.flush();
        embeddings.saveAndFlush(new TicketEmbedding(ticket.getId(), "model-a", numbers));
        return ticket;
    }
}
