package com.learning.supportagent.knowledge;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * A test email for the search, with the answer that a person decided is right.
 *
 * @param ticket number of the demo ticket that must be found; 0 if nothing may be found
 */
public record SearchEmail(int ticket, String subject, String body) {

    /** Reads {@code src/test/resources/search-emails.yml}. */
    public static List<SearchEmail> readAll() throws IOException {
        try (InputStream file = SearchEmail.class.getResourceAsStream("/search-emails.yml")) {
            List<Map<String, Object>> emails = new Yaml().load(file);
            return emails.stream().map(email -> new SearchEmail((Integer) email.get("ticket"),
                    (String) email.get("subject"), ((String) email.get("body")).strip())).toList();
        }
    }

    /** The same form as {@link TicketIndexer#textOf}. */
    String text() {
        return subject + "\n" + body;
    }

    public boolean hasMatch() {
        return ticket != 0;
    }
}
