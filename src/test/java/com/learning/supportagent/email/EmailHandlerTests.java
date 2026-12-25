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
            new IncomingEmail("<1@example.com>", "asha@example.com", "Error 502", "Down", false);

    private final TicketService tickets = mock(TicketService.class);
    private final TicketReplySender replies = mock(TicketReplySender.class);
    private final EmailHandler handler = new EmailHandler(tickets, replies);

    /** A second copy of the same email in one check gives no second ticket and no second reply. */
    @Test
    void ignoresEmailThatHasTicket() {
        when(tickets.hasTicketFor("<1@example.com>")).thenReturn(true);

        handler.handle(EMAIL);

        verify(tickets, never()).create(any(), any(), any(), any());
        verify(replies, never()).sendTicketCreated(any(), any());
    }

    /** An error stays inside, so later emails are still handled. Without a ticket, no reply. */
    @Test
    void doesNotPassErrorsOn() {
        when(tickets.create(any(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("database is down"));

        assertThatCode(() -> handler.handle(EMAIL)).doesNotThrowAnyException();
        verify(replies, never()).sendTicketCreated(any(), any());
    }
}
