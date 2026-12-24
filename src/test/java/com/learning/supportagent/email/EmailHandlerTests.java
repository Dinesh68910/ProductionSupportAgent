package com.learning.supportagent.email;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.learning.supportagent.ticketing.TicketService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

/** Tests the special cases. {@code EmailToTicketTests} covers the normal path. */
class EmailHandlerTests {

    private static final IncomingEmail EMAIL =
            new IncomingEmail("<1@example.com>", "asha@example.com", "Error 502", "Down");

    private final TicketService tickets = mock(TicketService.class);
    private final EmailHandler handler = new EmailHandler(tickets);

    /** A second copy of the same email in one check gives no second ticket. */
    @Test
    void ignoresEmailThatHasTicket() {
        when(tickets.hasTicketFor("<1@example.com>")).thenReturn(true);

        handler.handle(EMAIL);

        verify(tickets, never()).create(any(), any(), any(), any());
    }

    /** An error stays inside, so the emails after this one are still handled. */
    @Test
    void doesNotPassErrorsOn() {
        when(tickets.create(any(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("database is down"));

        assertThatCode(() -> handler.handle(EMAIL)).doesNotThrowAnyException();
    }
}
