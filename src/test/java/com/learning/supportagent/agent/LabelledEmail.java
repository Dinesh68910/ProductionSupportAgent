package com.learning.supportagent.agent;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * A test email with the answer that a person decided is right.
 *
 * @param error text that the error must contain; empty if the AI must find no error
 */
record LabelledEmail(String subject, String body, Category category, Urgency urgency, String error) {

    /**
     * Reads one of the files in {@code src/test/resources/labelled-emails}.
     *
     * @param set {@code practice} or {@code check}
     */
    static List<LabelledEmail> read(String set) throws IOException {
        try (InputStream file = LabelledEmail.class.getResourceAsStream("/labelled-emails/" + set + ".yml")) {
            List<Map<String, String>> emails = new Yaml().load(file);
            return emails.stream().map(email -> new LabelledEmail(
                    email.get("subject"),
                    email.get("body").strip(), // as EmailTextCleaner does
                    Category.valueOf(email.get("category")),
                    Urgency.valueOf(email.get("urgency")),
                    email.get("error"))).toList();
        }
    }

    /** Tells whether the error of an analysis is right. The model may copy more text than needed. */
    boolean hasRightError(TicketAnalysis analysis) {
        return error.isEmpty() ? analysis.error().isEmpty()
                : analysis.error().toLowerCase().contains(error.toLowerCase());
    }
}
