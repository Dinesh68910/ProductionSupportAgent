package com.learning.supportagent.email;

import jakarta.mail.Address;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.integration.mail.inbound.ImapMailReceiver;

/** Reads emails from the mailbox and turns them into {@link IncomingEmail} objects. */
public class InboxReader {

    private static final Logger log = LoggerFactory.getLogger(InboxReader.class);

    /** One email ID, such as {@code <abc@example.com>}. */
    private static final Pattern EMAIL_ID = Pattern.compile("<[^<>\\s]+>");

    private final ImapMailReceiver receiver;

    public InboxReader(ImapMailReceiver receiver) {
        this.receiver = receiver;
    }

    /**
     * Reads the recent emails that have no ticket yet; the receiver filters out the others. One
     * unreadable email is logged and skipped, so it cannot block the others.
     *
     * @return the emails, possibly none
     * @throws MessagingException if the mailbox cannot be reached; the next check tries again
     */
    public List<IncomingEmail> readEmails() throws MessagingException {
        List<IncomingEmail> emails = new ArrayList<>();
        for (Object message : receiver.receive()) {
            try {
                emails.add(toEmail((MimeMessage) message));
            } catch (MessagingException | IOException e) {
                log.warn("Skipped an email that cannot be read: {}", e.getMessage());
            }
        }
        return emails;
    }

    /** Copies the parts we need out of the mail library's object. */
    private IncomingEmail toEmail(MimeMessage message) throws MessagingException, IOException {
        String subject = message.getSubject();
        String sender = senderOf(message);
        return new IncomingEmail(idOf(message), sender,
                subject == null ? "" : EmailTextCleaner.clean(subject), bodyOf(message),
                AutomaticEmailDetector.isAutomatic(message, sender), referencesOf(message));
    }

    /**
     * Returns the IDs of the earlier emails in the conversation. Mail programs write them in hidden
     * headers when someone answers. At most 100, so a strange email cannot cause a huge search.
     */
    private static List<String> referencesOf(MimeMessage message) throws MessagingException {
        String headers = message.getHeader("References", " ") + " " + message.getHeader("In-Reply-To", " ");
        return EMAIL_ID.matcher(headers).results().map(MatchResult::group).distinct().limit(100).toList();
    }

    /**
     * Returns the ID used to recognize an email. Nearly every email has a Message-ID header. For
     * the rare one without it, the sent date, sender and subject together serve as the ID.
     */
    static String idOf(MimeMessage message) throws MessagingException {
        String messageId = message.getMessageID();
        if (messageId != null && !messageId.isBlank()) {
            return messageId.strip();
        }
        return "no-id:" + message.getSentDate() + ":" + senderOf(message) + ":" + message.getSubject();
    }

    /** Returns only the address: {@code Asha <asha@example.com>} becomes {@code asha@example.com}. */
    private static String senderOf(MimeMessage message) throws MessagingException {
        Address[] from = message.getFrom();
        if (from == null || from.length == 0) {
            return "unknown";
        }
        return from[0] instanceof InternetAddress address ? address.getAddress() : from[0].toString();
    }

    /**
     * Returns the email's text, cleaned. Uses the plain text version when there is one, because it
     * needs no conversion, and the HTML version otherwise.
     */
    private String bodyOf(MimeMessage message) throws MessagingException, IOException {
        String plainText = EmailTextCleaner.clean(findText(message, "text/plain"));
        if (!plainText.isEmpty()) {
            return plainText;
        }
        return EmailTextCleaner.htmlToText(findText(message, "text/html"));
    }

    /**
     * Searches an email for text of one type. Most emails are a "multipart" container with the same
     * text twice, as plain text and as HTML, so this looks through the parts, and parts of parts.
     * Attached files are ignored: a log file is not the message.
     *
     * @param type {@code text/plain} or {@code text/html}
     * @return the first text found, or an empty string
     */
    private String findText(Part part, String type) throws MessagingException, IOException {
        if (Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())) {
            return "";
        }
        if (part.isMimeType(type)) {
            return part.getContent().toString();
        }
        if (part.getContent() instanceof Multipart parts) {
            for (int i = 0; i < parts.getCount(); i++) {
                String text = findText(parts.getBodyPart(i), type);
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        return "";
    }
}
