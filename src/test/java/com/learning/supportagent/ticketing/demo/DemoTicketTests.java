package com.learning.supportagent.ticketing.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.rules.InstructionDetector;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks the invented tickets themselves. Bad data would later look like a bad search. */
class DemoTicketTests {

    @Test
    void has50DifferentTickets() throws IOException {
        List<DemoTicket> tickets = DemoTicket.readAll();

        assertThat(tickets).hasSize(50);
        assertThat(tickets).extracting(DemoTicket::number).doesNotHaveDuplicates()
                .allSatisfy(number -> assertThat(number).isBetween(1, 1000)); // real tickets start at 1001
        assertThat(tickets).extracting(DemoTicket::subject).doesNotHaveDuplicates();
    }

    /** The "Done when" check of Task 8 searches for this ticket. */
    @Test
    void containsPaymentTicketWithError502() throws IOException {
        assertThat(DemoTicket.readAll()).filteredOn(ticket -> ticket.body().contains("502"))
                .singleElement()
                .satisfies(ticket -> assertThat(ticket.subject()).contains("payment"));
    }

    /** Later the AI reads these texts, so none may look like an order to it. */
    @Test
    void looksHarmless() throws IOException {
        InstructionDetector detector = new InstructionDetector();

        assertThat(DemoTicket.readAll()).noneMatch(ticket -> detector.looksLikeInstructions(
                ticket.subject() + "\n" + ticket.body() + "\n" + ticket.solution()));
    }
}
