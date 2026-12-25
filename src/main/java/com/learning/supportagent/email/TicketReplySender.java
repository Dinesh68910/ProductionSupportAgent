package com.learning.supportagent.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Tells the sender of an email that a ticket was created, when it is safe to reply. */
@Component
public class TicketReplySender {

    private static final Logger log = LoggerFactory.getLogger(TicketReplySender.class);
    private static final Pattern TICKET_NUMBER = Pattern.compile("\\[TKT-\\d+]");

    private final JavaMailSender mailSender;
    private final String ownAddress;
    private final boolean enabled;

    /**
     * @param mailSender sends emails with the {@code spring.mail} settings
     * @param inbox      gives the agent's own address
     * @param enabled    false = never send a reply
     */
    public TicketReplySender(JavaMailSender mailSender, InboxProperties inbox,
                             @Value("${reply.enabled}") boolean enabled) {
        this.mailSender = mailSender;
        this.ownAddress = inbox.username();
        this.enabled = enabled;
    }

    /**
     * Sends "[TKT-1001] ticket created", unless replying is not allowed.
     *
     * <p>A failed reply is logged and not tried again: the ticket is already saved, and trying again
     * could send the same reply twice.
     *
     * @param ticketNumber number of the new ticket
     * @param email        the email that created it
     */
    public void sendTicketCreated(String ticketNumber, IncomingEmail email) {
        String reason = reasonNotToReply(email);
        if (reason != null) {
            log.info("{}: no reply to {}, {}", ticketNumber, email.sender(), reason);
            return;
        }
        try {
            mailSender.send(createReply(ticketNumber, email));
            log.info("{}: reply sent to {}", ticketNumber, email.sender());
        } catch (MailException | MessagingException e) {
            log.error("{}: the reply to {} failed", ticketNumber, email.sender(), e);
        }
    }

    /** Returns why this email must not get a reply, or null if a reply is allowed. */
    private String reasonNotToReply(IncomingEmail email) {
        if (!enabled) {
            return "replies are turned off";
        }
        if (email.automatic()) {
            return "it is an automatic email";
        }
        if (email.sender().equalsIgnoreCase(ownAddress)) {
            return "it is the agent's own address";
        }
        if (TICKET_NUMBER.matcher(email.subject()).find()) {
            return "it answers one of our replies";
        }
        return null;
    }

    /**
     * Builds the reply. It never repeats text from the email: a sender address can be faked, and the
     * agent would then deliver someone's text to a stranger.
     */
    private MimeMessage createReply(String ticketNumber, IncomingEmail email) throws MessagingException {
        MimeMessage reply = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(reply, "UTF-8");
        helper.setFrom(ownAddress);
        helper.setTo(email.sender());
        helper.setSubject("[" + ticketNumber + "] ticket created");
        helper.setText("""
                Hello,

                We received your email and created ticket %s.
                To add more information, reply to this email and keep the ticket number in the subject.

                This is an automatic message.
                """.formatted(ticketNumber));

        // Tell other programs that this is automatic, so that they do not answer it.
        reply.setHeader("Auto-Submitted", "auto-replied");
        reply.setHeader("X-Auto-Response-Suppress", "All"); // the same for Outlook
        if (email.messageId().startsWith("<")) { // a real ID, not our own "no-id:" replacement
            reply.setHeader("In-Reply-To", email.messageId());
            reply.setHeader("References", email.messageId());
        }
        return reply;
    }
}
