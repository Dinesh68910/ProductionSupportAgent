package com.learning.supportagent.ticketing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.ticketing.login.AppUser;
import com.learning.supportagent.ticketing.login.AppUserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;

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

    @Autowired
    private AppUserRepository users;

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

    @Test
    void countsTicketsByStatus() {
        service.create("<2@example.com>", "ravi@example.com", "Login", "x");
        service.update(ticket.getId(), new TicketForm(0, TicketStatus.RESOLVED, null, "Reset"));

        assertThat(service.countByStatus()).containsExactly(
                Map.entry(TicketStatus.NEW, 1L), Map.entry(TicketStatus.IN_PROGRESS, 0L),
                Map.entry(TicketStatus.RESOLVED, 1L));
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

    /** People may type the number with or without the prefix. */
    @ParameterizedTest
    @ValueSource(strings = {"TKT-%d", "tkt-%d", "%d", "  %d "})
    void findsTicketByNumber(String text) {
        assertThat(service.findByNumber(text.formatted(ticket.getId()))).contains(ticket);
    }

    /** Anything that is not exactly a known number finds nothing, and never causes an error. */
    @ParameterizedTest
    @ValueSource(strings = {"", "1", "TKT-", "502 error", "99999999999999999999999", "' OR 1=1"})
    void findsNothingForOtherText(String text) {
        assertThat(service.findByNumber(text)).isEmpty();
    }

    /** 21 tickets with 20 on a page: the oldest one is alone on the second page. */
    @Test
    void listsNewestFirstInPages() {
        for (int i = 2; i <= 21; i++) {
            service.create("<" + i + "@example.com>", "asha@example.com", "Login", "x");
        }

        assertThat(service.list(null, 0)).hasSize(20)
                .extracting(Ticket::getId).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(service.list(TicketStatus.NEW, 1)).containsExactly(ticket);
        assertThat(service.list(null, -1).getNumber()).isZero();
        assertThat(service.list(TicketStatus.RESOLVED, 0)).isEmpty();
    }

    @Test
    void savesStatusAssigneeAndSolution() {
        AppUser roja = users.save(new AppUser("roja@example.com", "Roja", "hash"));

        service.update(ticket.getId(),
                new TicketForm(0, TicketStatus.RESOLVED, roja.getId(), "  Restarted the server.\n"));

        Ticket saved = service.find(ticket.getId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(saved.getAssignee()).isEqualTo(roja);
        assertThat(saved.getSolution()).isEqualTo("Restarted the server.");
        assertThat(saved.getVersion()).isEqualTo(1);
    }

    /** Task 8 learns from resolved tickets, so each one needs a solution. */
    @ParameterizedTest
    @ValueSource(strings = {"", "  \n "})
    void refusesResolvedWithoutSolution(String solution) {
        assertThatThrownBy(() -> service.update(ticket.getId(),
                new TicketForm(0, TicketStatus.RESOLVED, null, solution)))
                .isInstanceOf(TicketChangeRefusedException.class).hasMessageContaining("solution");
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.NEW);
    }

    @Test
    void refusesUnknownPersonAndMissingStatus() {
        assertThatThrownBy(() -> service.update(ticket.getId(),
                new TicketForm(0, TicketStatus.NEW, 999_999L, ""))).isInstanceOf(TicketChangeRefusedException.class);
        assertThatThrownBy(() -> service.update(ticket.getId(),
                new TicketForm(0, null, null, ""))).isInstanceOf(TicketChangeRefusedException.class);
    }

    /** Both admins opened version 0. The second one to save must not overwrite the first. */
    @Test
    void refusesChangeOfOldVersion() {
        service.update(ticket.getId(), new TicketForm(0, TicketStatus.IN_PROGRESS, null, "First"));

        assertThatThrownBy(() -> service.update(ticket.getId(),
                new TicketForm(0, TicketStatus.NEW, null, "Second")))
                .isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(ticket.getSolution()).isEqualTo("First");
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
