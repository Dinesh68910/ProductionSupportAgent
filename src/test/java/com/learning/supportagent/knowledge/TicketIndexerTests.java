package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tests which tickets get an embedding, with a fake model and a temporary PostgreSQL. Every change is
 * really saved, as in the running app, so the tests clean up themselves.
 */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, TicketService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TicketIndexerTests {

    private static final Response<Embedding> NUMBERS = Response.from(Embedding.from(new float[] {0.6f, -0.8f}));

    @Autowired
    private TicketEmbeddingRepository embeddings;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private TicketService ticketService;

    private final EmbeddingModel model = mock(EmbeddingModel.class);

    /** The embeddings disappear together with their tickets. */
    @AfterEach
    void deleteAll() {
        tickets.deleteAll();
        assertThat(embeddings.count()).isZero();
    }

    @Test
    void savesProblemWithoutSolutionAndOnlyOnce() {
        Ticket ticket = solved("Payment", "Error 502");
        when(model.embed("search_document: Payment\nError 502")).thenReturn(NUMBERS);

        index("model-a");
        index("model-a");

        TicketEmbedding saved = embeddings.findById(ticket.getId()).orElseThrow();
        assertThat(saved.getEmbedding()).containsExactly(0.6f, -0.8f);
        assertThat(saved.getModel()).isEqualTo("model-a");
        verify(model, times(1)).embed(anyString());
    }

    /** A ticket without a solution cannot help anybody. */
    @Test
    void ignoresOpenTickets() {
        ticketService.create("<open@example.com>", "asha@example.com", "Payment", "Error 502");

        index("model-a");

        verifyNoInteractions(model);
    }

    /** The first ticket is saved, the second fails, the third is not tried. The next run does both. */
    @Test
    void continuesAfterFailure() {
        solved("One", "x");
        solved("Two", "x");
        solved("Three", "x");
        when(model.embed(anyString())).thenReturn(NUMBERS)
                .thenThrow(new RuntimeException("Ollama is off")).thenReturn(NUMBERS);

        index("model-a");
        assertThat(embeddings.count()).isEqualTo(1);
        verify(model, times(2)).embed(anyString());

        index("model-a");
        assertThat(embeddings.count()).isEqualTo(3);
    }

    /** Numbers of two models cannot be compared, so the old ones are replaced. */
    @Test
    void replacesEmbeddingsOfAnotherModel() {
        Ticket ticket = solved("Payment", "Error 502");
        when(model.embed(anyString())).thenReturn(NUMBERS);

        index("model-a");
        index("model-b");

        assertThat(embeddings.count()).isEqualTo(1);
        assertThat(embeddings.findById(ticket.getId()).orElseThrow().getModel()).isEqualTo("model-b");
    }

    private void index(String modelName) {
        AgentProperties.Ai ai = new AgentProperties.Ai("http://localhost", "chat", modelName, 0,
                Duration.ofSeconds(1));
        new TicketIndexer(new TextEmbedder(model), embeddings, new AgentProperties(ai, null, null)).indexNew();
    }

    private Ticket solved(String subject, String body) {
        Ticket ticket = ticketService.create("<" + subject + "@example.com>", "asha@example.com", subject, body);
        ticketService.update(ticket.getId(), new TicketForm(0, TicketStatus.RESOLVED, null, "Restarted it"));
        return ticket;
    }
}
