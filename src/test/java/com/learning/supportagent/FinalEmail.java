package com.learning.supportagent;

import com.learning.supportagent.agent.Category;
import com.learning.supportagent.agent.Urgency;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * One of the 30 emails for the last measurement, with the answers that a person decided are right.
 *
 * @param ticket number of the demo ticket about the same problem; 0 if there is none
 * @param team   who must work on the email if there is no fix to suggest
 */
record FinalEmail(String subject, String body, Category category, Urgency urgency, int ticket, String team) {

    /** Reads {@code src/test/resources/final-emails.yml}. */
    static List<FinalEmail> readAll() throws IOException {
        try (InputStream file = FinalEmail.class.getResourceAsStream("/final-emails.yml")) {
            List<Map<String, Object>> emails = new Yaml().load(file);
            return emails.stream().map(email -> new FinalEmail(
                    (String) email.get("subject"),
                    ((String) email.get("body")).strip(), // as EmailTextCleaner does
                    Category.valueOf((String) email.get("category")),
                    Urgency.valueOf((String) email.get("urgency")),
                    (Integer) email.get("ticket"),
                    (String) email.get("team"))).toList();
        }
    }

    boolean hasMatch() {
        return ticket != 0;
    }

    /** What the agent should do, for example {@code TKT-905} or {@code Access Team}. */
    String rightResult() {
        return hasMatch() ? "TKT-" + ticket : team;
    }
}
