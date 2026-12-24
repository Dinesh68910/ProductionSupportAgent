package com.learning.supportagent.email;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Folder;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/** Connects to the mailbox once at startup, to show early whether the settings are right. */
@Component
@ConditionalOnBooleanProperty("inbox.enabled")
public class InboxConnectionCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InboxConnectionCheck.class);

    private final InboxProperties inbox;

    public InboxConnectionCheck(InboxProperties inbox) {
        this.inbox = inbox;
    }

    /**
     * Runs once after startup and logs the result. A mail problem does not stop the application,
     * so the ticket pages will still work when Gmail is unavailable.
     */
    @Override
    public void run(ApplicationArguments args) {
        try {
            log.info("Connected to inbox of {}: {} messages", inbox.username(), countMessages());
        } catch (AuthenticationFailedException e) {
            log.error("The mail server refused the login. Check MAIL_USERNAME and MAIL_PASSWORD");
        } catch (MessagingException e) {
            log.error("Cannot read the inbox at {}:{}: {}", inbox.host(), inbox.port(), e.getMessage());
        }
    }

    /**
     * Logs in, opens the folder and counts its messages. Opens it read-only, so nothing in the
     * mailbox changes, and always closes the connection.
     *
     * @return number of messages in the folder, read and unread
     * @throws MessagingException if the login, the network or the folder fails
     */
    int countMessages() throws MessagingException {
        Session session = Session.getInstance(connectionSettings());
        try (Store store = session.getStore(inbox.protocol())) {
            store.connect(inbox.host(), inbox.port(), inbox.username(), inbox.password());
            try (Folder folder = store.getFolder(inbox.folder())) {
                folder.open(Folder.READ_ONLY);
                return folder.getMessageCount();
            }
        }
    }

    /** Builds the mail library's settings: 10-second limits, so a bad network cannot hang us. */
    private Properties connectionSettings() {
        Properties settings = new Properties();
        String prefix = "mail." + inbox.protocol();
        settings.setProperty(prefix + ".connectiontimeout", "10000");
        settings.setProperty(prefix + ".timeout", "10000");
        return settings;
    }
}
