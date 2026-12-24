package com.learning.supportagent.email;

import com.learning.supportagent.ticketing.TicketService;
import jakarta.mail.Authenticator;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.ReceivedDateTerm;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.core.MessageSource;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.dsl.Pollers;
import org.springframework.integration.expression.FunctionExpression;
import org.springframework.integration.mail.inbound.ImapMailReceiver;
import org.springframework.messaging.support.GenericMessage;

/** Connects the parts that check the inbox on a timer. */
@Configuration
@ConditionalOnBooleanProperty("inbox.enabled")
public class InboxPollingConfig {

    /**
     * Creates Spring Integration's IMAP client.
     *
     * <p>We search by date and leave emails unread. The default would mark an email as handled
     * before our code has processed it, so a crash at that moment would lose the email.
     */
    @Bean
    ImapMailReceiver mailReceiver(InboxProperties inbox, TicketService tickets) {
        // The login is passed separately, so that the password is never part of a URL.
        ImapMailReceiver receiver = new ImapMailReceiver("%s://%s:%d/%s"
                .formatted(inbox.protocol(), inbox.host(), inbox.port(), inbox.folder()));
        receiver.setJavaMailAuthenticator(new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(inbox.username(), inbox.password());
            }
        });
        receiver.setJavaMailProperties(timeouts(inbox.protocol()));
        receiver.setSearchTermStrategy((flags, folder) -> new ReceivedDateTerm(ComparisonTerm.GE,
                Date.from(Instant.now().minus(inbox.lookbackDays(), ChronoUnit.DAYS))));
        // Checked before the content is downloaded, so old emails cost almost nothing.
        receiver.setSelectorExpression(
                new FunctionExpression<MimeMessage>(message -> isNew(message, tickets)));
        // Use the full downloaded copy. Otherwise text + HTML emails fail with FolderClosedException,
        // because their parts would be fetched after the folder is closed.
        receiver.setSimpleContent(true);
        receiver.setShouldMarkMessagesAsRead(false);
        receiver.setFlaggedAsFallback(false); // do not put a star on emails either
        return receiver;
    }

    @Bean
    InboxReader inboxReader(ImapMailReceiver mailReceiver) {
        return new InboxReader(mailReceiver);
    }

    /**
     * The flow: wait 30 seconds, read the new emails, split the list into single emails, then give
     * each one to {@link EmailHandler}, which saves a ticket.
     * If a check fails, Spring logs the error and the next check still runs.
     */
    @Bean
    IntegrationFlow inboxFlow(InboxReader inboxReader, InboxProperties inbox,
                              EmailHandler emailHandler) {
        return IntegrationFlow
                .from(emailSource(inboxReader),
                        source -> source.poller(Pollers.fixedDelay(inbox.pollInterval())))
                .split()
                .handle(IncomingEmail.class, (email, headers) -> {
                    emailHandler.handle(email);
                    return null; // the flow ends here
                })
                .get();
    }

    /** An email is new if it has no ticket. If its ID cannot be read, it also counts as new. */
    private boolean isNew(MimeMessage message, TicketService tickets) {
        try {
            return !tickets.hasTicketFor(InboxReader.idOf(message));
        } catch (MessagingException e) {
            return true;
        }
    }

    /** Lets the timer call {@link InboxReader#readEmails()}; null tells Spring there is no email. */
    private MessageSource<List<IncomingEmail>> emailSource(InboxReader inboxReader) {
        return () -> {
            try {
                List<IncomingEmail> emails = inboxReader.readEmails();
                return emails.isEmpty() ? null : new GenericMessage<>(emails);
            } catch (MessagingException e) {
                throw new IllegalStateException("Cannot read the inbox: " + e.getMessage(), e);
            }
        };
    }

    /** 10-second limits, so that a bad network cannot block the checks. */
    private Properties timeouts(String protocol) {
        Properties settings = new Properties();
        settings.setProperty("mail." + protocol + ".connectiontimeout", "10000");
        settings.setProperty("mail." + protocol + ".timeout", "10000");
        return settings;
    }
}
