package com.learning.supportagent.ticketing;

import com.learning.supportagent.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks the tickets table, entity and repository together. Each test's changes are undone. */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import(TestDatabase.class)
class TicketRepositoryTests {

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private TestEntityManager entityManager;

    /** Saves a ticket, forgets it in Java, and reads it back from the table. */
    @Test
    void savesAndReadsTicket() {
        Long id = tickets.save(ticket("<1@example.com>")).getId();
        entityManager.flush();
        entityManager.clear(); // otherwise JPA returns the same object without reading the table

        Ticket saved = tickets.findById(id).orElseThrow();

        assertThat(saved.getMessageId()).isEqualTo("<1@example.com>");
        assertThat(saved.getSender()).isEqualTo("asha@example.com");
        assertThat(saved.getSubject()).isEqualTo("Payment page down");
        assertThat(saved.getBody()).isEqualTo("Error 502\nsince 10:15");
        assertThat(saved.getStatus()).isEqualTo(TicketStatus.NEW);
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    /** Numbers start at 1001 or later (a number is never reused) and go up by one. */
    @Test
    void numbersTicketsInOrder() {
        Ticket first = tickets.save(ticket("<1@example.com>"));
        Ticket second = tickets.save(ticket("<2@example.com>"));

        assertThat(first.getId()).isGreaterThanOrEqualTo(1001);
        assertThat(first.getNumber()).isEqualTo("TKT-" + first.getId());
        assertThat(second.getId()).isEqualTo(first.getId() + 1);
    }

    /** Asking for the number too early must fail clearly instead of returning "TKT-null". */
    @Test
    void hasNoNumberBeforeSaving() {
        assertThatThrownBy(() -> ticket("<1@example.com>").getNumber())
                .isInstanceOf(IllegalStateException.class);
    }

    /** The database refuses a second ticket for the same email. */
    @Test
    void refusesSecondTicketForSameEmail() {
        tickets.saveAndFlush(ticket("<1@example.com>"));

        assertThat(tickets.existsByMessageId("<1@example.com>")).isTrue();
        assertThat(tickets.existsByMessageId("<other@example.com>")).isFalse();
        assertThatThrownBy(() -> tickets.saveAndFlush(ticket("<1@example.com>")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Ticket ticket(String messageId) {
        return new Ticket(messageId, "asha@example.com", "Payment page down", "Error 502\nsince 10:15");
    }
}
