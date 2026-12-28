package com.learning.supportagent.ticketing.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.TicketStatus;
import com.learning.supportagent.ticketing.analysis.SavedAnalysisRepository;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Saves the tickets in a temporary PostgreSQL. Each test's changes are undone. */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "demo.solved-tickets=true",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, DemoTicketLoader.class})
class DemoTicketLoaderTests {

    @Autowired
    private DemoTicketLoader loader;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private SavedAnalysisRepository analyses;

    @Autowired
    private JdbcClient database;

    @Test
    void savesSolvedTickets() throws IOException {
        loader.run(null);

        DemoTicket expected = DemoTicket.readAll().get(0);
        Ticket saved = tickets.findById((long) expected.number()).orElseThrow();
        assertThat(tickets.count()).isEqualTo(50);
        assertThat(saved.getSubject()).isEqualTo(expected.subject());
        assertThat(saved.getBody()).isEqualTo(expected.body());
        assertThat(saved.getSolution()).isEqualTo(expected.solution());
        assertThat(saved.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(saved.getCreatedAt()).isEqualTo(Instant.parse(expected.created() + "T09:00:00Z"));
    }

    /** A second start adds nothing and keeps what an admin has changed. */
    @Test
    void changesNothingAtSecondStart() throws IOException {
        loader.run(null);
        database.sql("UPDATE tickets SET solution = 'Better text' WHERE id = 901").update();

        loader.run(null);

        assertThat(tickets.count()).isEqualTo(50);
        assertThat(tickets.findById(901L).orElseThrow().getSolution()).isEqualTo("Better text");
    }

    /** Real tickets keep their own numbers. */
    @Test
    void doesNotUseNumbersOfRealTickets() throws IOException {
        loader.run(null);

        Ticket real = tickets.saveAndFlush(new Ticket("<1@example.com>", "asha@example.com", "Hi", "Help"));

        assertThat(real.getId()).isGreaterThanOrEqualTo(1001);
    }

    /** Otherwise 50 old tickets would keep the AI busy while a new email waits. */
    @Test
    void doesNotGiveSolvedTicketsToTheAi() throws IOException {
        loader.run(null);
        Ticket real = tickets.saveAndFlush(new Ticket("<1@example.com>", "asha@example.com", "Hi", "Help"));

        assertThat(analyses.findWaitingTickets(Instant.now(), Limit.of(100)))
                .extracting(Ticket::getId).containsExactly(real.getId());
    }
}
