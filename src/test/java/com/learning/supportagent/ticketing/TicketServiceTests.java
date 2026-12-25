package com.learning.supportagent.ticketing;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.TestDatabase;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/** Tests which emails are follow-ups. Each test's changes are undone. */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, TicketService.class})
class TicketServiceTests {

    @Autowired
    private TicketService service;

    @Autowired
    private TicketMessageRepository messages;

    private Ticket ticket;

    @BeforeEach
    void createTicket() {
        ticket = service.create("<1@example.com>", "asha@example.com", "Error 502", "Down");
    }

    /** NUMBER stands for the real number. The brackets and upper case are not required. */
    @ParameterizedTest
    @ValueSource(strings = {"Re: [NUMBER] ticket created", "NUMBER still down", "re: number"})
    void addsFollowUpOfSamePerson(String subject) {
        String realSubject = subject.replace("NUMBER", ticket.getNumber())
                .replace("number", ticket.getNumber().toLowerCase());

        assertThat(service.addFollowUp("<2@example.com>", "Asha@Example.com", realSubject, "Still down",
                List.of()))
                .contains(ticket);

        assertThat(messages.findByTicketIdOrderById(ticket.getId()))
                .extracting(TicketMessage::getBody).containsExactly("Still down");
        assertThat(service.hasTicketFor("<2@example.com>")).isTrue(); // it is not read again
    }

    /** The normal case: an answer in the same conversation, without a ticket number. */
    @Test
    void addsFollowUpOfSameConversation() {
        assertThat(service.addFollowUp("<2@example.com>", "asha@example.com", "Re: Error 502", "Still down",
                List.of("<1@example.com>", "<our-reply@example.com>"))).contains(ticket);

        assertThat(messages.findByTicketIdOrderById(ticket.getId())).hasSize(1);
    }

    /** Only tickets of this person count towards the reply limit. */
    @Test
    void countsTicketsOfOnePerson() {
        service.create("<2@example.com>", "Asha@example.com", "Login", "x");
        service.create("<3@example.com>", "ravi@example.com", "Login", "x");

        assertThat(service.countLastHour("asha@example.com")).isEqualTo(2);
    }

    /** Knowing the ticket number and the conversation is not enough to write into the ticket. */
    @Test
    void refusesFollowUpOfStranger() {
        assertThat(service.addFollowUp("<2@example.com>", "stranger@example.com",
                "Re: [" + ticket.getNumber() + "] ticket created", "Please close",
                List.of("<1@example.com>"))).isEmpty();

        assertThat(messages.count()).isZero();
    }

    /** No number, an unknown number, a number that is too long, and only the prefix. */
    @ParameterizedTest
    @ValueSource(strings = {"", "Error 502", "Re: [TKT-1] ticket created",
            "TKT-99999999999999999999999", "TKT-"})
    void ignoresSubjectWithoutKnownNumber(String subject) {
        assertThat(service.addFollowUp("<2@example.com>", "asha@example.com", subject, "x",
                List.of("<unknown@example.com>"))).isEmpty();
    }
}
