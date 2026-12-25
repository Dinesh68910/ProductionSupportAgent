package com.learning.supportagent.email;

import com.learning.supportagent.ticketing.TicketService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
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
    private final TicketService tickets;
    private final ReplyProperties settings;
    private final String plainTemplate;
    private final String htmlTemplate;

    /**
     * @param mailSender sends emails with the {@code spring.mail} settings
     * @param inbox      gives the agent's own address
     * @param tickets    tells how many tickets a person created lately
     * @param settings   the {@code reply} settings
     */
    public TicketReplySender(JavaMailSender mailSender, InboxProperties inbox, TicketService tickets,
                             ReplyProperties settings) {
        this.mailSender = mailSender;
        this.ownAddress = inbox.username();
        this.tickets = tickets;
        this.settings = settings;
        this.plainTemplate = readTemplate("mail/ticket-created.txt");
        this.htmlTemplate = readTemplate("mail/ticket-created.html");
    }

    /**
     * Answers "[TKT-1001] ticket created" in the sender's own conversation, unless replying is not
     * allowed.
     *
     * <p>A failed reply is logged and not tried again: the ticket is already saved, and trying again
     * could send the same reply twice.
     *
     * @param ticketNumber number of the new ticket
     * @param email        the email that created it
     */
    public void sendTicketCreated(String ticketNumber, IncomingEmail email) {
        try {
            String reason = reasonNotToReply(email);
            if (reason != null) {
                log.info("{}: no reply to {}, {}", ticketNumber, email.sender(), reason);
                return;
            }
            mailSender.send(createReply(ticketNumber, email));
            log.info("{}: reply sent to {}", ticketNumber, email.sender());
        } catch (RuntimeException | MessagingException | IOException e) {
            log.error("{}: the reply to {} failed", ticketNumber, email.sender(), e);
        }
    }

    /** Returns why this email must not get a reply, or null if a reply is allowed. */
    private String reasonNotToReply(IncomingEmail email) {
        if (!settings.enabled()) {
            return "replies are turned off";
        }
        if (email.automatic()) {
            return "it is an automatic email";
        }
        if (email.sender().equalsIgnoreCase(ownAddress)) {
            return "it is the agent's own address";
        }
        if (TICKET_NUMBER.matcher(email.subject()).find()) {
            return "it already has a ticket number";
        }
        if (tickets.countLastHour(email.sender()) > settings.maxPerHour()) {
            return "this person got enough replies in the last hour";
        }
        return null;
    }

    /**
     * Builds the reply so that mail programs show it inside the sender's conversation. Gmail needs
     * both: the same subject, and the headers that name the earlier emails.
     *
     * <p>The same content is sent as HTML and as plain text, and the mail program picks one.
     *
     * <p>The text never repeats the email's body: a sender address can be faked, and the agent would
     * then deliver someone's text to a stranger.
     */
    private MimeMessage createReply(String ticketNumber, IncomingEmail email)
            throws MessagingException, IOException {
        MimeMessage reply = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(reply, true, "UTF-8"); // true: text and HTML
        helper.setFrom(ownAddress, settings.senderName());
        helper.setTo(email.sender());
        helper.setSubject(replySubject(email.subject()));
        helper.setText(fill(plainTemplate, ticketNumber), fill(htmlTemplate, ticketNumber));

        // Tell other programs that this is automatic, so that they do not answer it.
        reply.setHeader("Auto-Submitted", "auto-replied");
        reply.setHeader("X-Auto-Response-Suppress", "All"); // the same for Outlook
        if (email.messageId().startsWith("<")) { // a real ID, not our own "no-id:" replacement
            reply.setHeader("In-Reply-To", email.messageId());
            List<String> conversation = new ArrayList<>(email.references());
            conversation.add(email.messageId());
            reply.setHeader("References", String.join("\r\n ", conversation)); // one ID per line
        }
        return reply;
    }

    /** Reads a template at startup, so a missing file is noticed at once. */
    private static String readTemplate(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the email template " + path, e);
        }
    }

    /** Puts the ticket number and our name into a template. */
    private String fill(String template, String ticketNumber) {
        return template.replace("{{number}}", ticketNumber)
                .replace("{{sender}}", settings.senderName());
    }

    /**
     * Returns the subject with "Re: " in front, unless it is already there. Line breaks are removed,
     * because in a subject they could be used to add other headers, such as more receivers.
     */
    private static String replySubject(String subject) {
        String oneLine = subject.replaceAll("[\\s\\p{Cntrl}]+", " ").strip();
        return oneLine.toLowerCase(Locale.ROOT).startsWith("re:") ? oneLine : "Re: " + oneLine;
    }
}
