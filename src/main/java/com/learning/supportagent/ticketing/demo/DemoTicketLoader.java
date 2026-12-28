package com.learning.supportagent.ticketing.demo;

import com.learning.supportagent.ticketing.TicketStatus;
import java.io.IOException;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves the invented, solved tickets at startup. Only exists with {@code demo.solved-tickets=true},
 * so invented data never gets into a database by accident.
 */
@Component
@ConditionalOnBooleanProperty("demo.solved-tickets")
public class DemoTicketLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoTicketLoader.class);

    private final JdbcClient database;

    public DemoTicketLoader(JdbcClient database) {
        this.database = database;
    }

    /**
     * Runs once after startup and saves the tickets that are not there yet. If one fails, none is
     * saved and the app stops with the error.
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        List<DemoTicket> tickets = DemoTicket.readAll();
        int added = tickets.stream().mapToInt(this::saveIfMissing).sum();
        log.info("Demo tickets: {} added, {} were already there", added, tickets.size() - added);
    }

    /**
     * Saves one ticket. This is SQL and not {@code TicketRepository}, because there the database
     * chooses the number. Here we choose it: below 1001, where real tickets start.
     *
     * @return 1 if the ticket was added, 0 if it was already there; that one is left as it is
     */
    private int saveIfMissing(DemoTicket ticket) {
        return database.sql("""
                        INSERT INTO tickets (id, message_id, sender, subject, body, status, created_at, solution)
                        VALUES (:id, :messageId, :sender, :subject, :body, :status, :createdAt, :solution)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", ticket.number())
                .param("messageId", "<demo-" + ticket.number() + "@example.com>")
                .param("sender", ticket.sender())
                .param("subject", ticket.subject())
                .param("body", ticket.body())
                .param("status", TicketStatus.RESOLVED.name())
                .param("createdAt", ticket.created().atTime(9, 0).atOffset(ZoneOffset.UTC))
                .param("solution", ticket.solution())
                .update();
    }
}
