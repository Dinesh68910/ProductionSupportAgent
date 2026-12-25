package com.learning.supportagent.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.util.Locale;
import java.util.Set;

/**
 * Recognizes emails that were sent by a program, not by a person. The agent must not reply to them:
 * two programs replying to each other would never stop.
 */
final class AutomaticEmailDetector {

    private static final Set<String> BULK = Set.of("bulk", "junk", "list", "auto_reply");

    private AutomaticEmailDetector() {
    }

    /**
     * Returns true if the hidden headers or the sender's address show an automatic email.
     *
     * @param message the email
     * @param sender  only the address of the sender, such as {@code no-reply@example.com}
     */
    static boolean isAutomatic(MimeMessage message, String sender) throws MessagingException {
        String autoSubmitted = header(message, "Auto-Submitted"); // the official marker
        return !autoSubmitted.isEmpty() && !autoSubmitted.equals("no")
                || BULK.contains(header(message, "Precedence"))
                || message.getHeader("List-Id") != null           // mailing lists
                || message.getHeader("List-Unsubscribe") != null  // newsletters
                || message.getHeader("X-Autoreply") != null       // older out-of-office programs
                || header(message, "Return-Path").equals("<>")    // "could not be delivered"
                || message.isMimeType("multipart/report")         // delivery reports
                || isProgramAddress(sender);
    }

    /** Recognizes addresses such as no-reply@, do_not_reply@ and mailer-daemon@. */
    private static boolean isProgramAddress(String sender) {
        String name = sender.toLowerCase(Locale.ROOT).replaceAll("@.*", "").replaceAll("[-_.]", "");
        return name.contains("noreply") || name.contains("donotreply")
                || name.startsWith("mailerdaemon") || name.equals("postmaster");
    }

    /** Returns one header in lower case without extra spaces, or an empty string. */
    private static String header(MimeMessage message, String name) throws MessagingException {
        String value = message.getHeader(name, null);
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
