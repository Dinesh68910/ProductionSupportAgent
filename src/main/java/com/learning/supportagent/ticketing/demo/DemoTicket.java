package com.learning.supportagent.ticketing.demo;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * One invented, solved ticket from {@code demo/solved-tickets.yml}.
 *
 * @param number   ticket number without {@code TKT-}
 * @param created  day on which the email arrived
 * @param solution how the problem was solved
 */
record DemoTicket(int number, LocalDate created, String sender, String subject, String body,
                  String solution) {

    private static final String FILE = "/demo/solved-tickets.yml";

    /** Reads all tickets from the file. A missing field stops the reading with an error. */
    static List<DemoTicket> readAll() throws IOException {
        try (InputStream file = DemoTicket.class.getResourceAsStream(FILE)) {
            List<Map<String, Object>> tickets = new Yaml().load(file);
            return tickets.stream().map(DemoTicket::from).toList();
        }
    }

    private static DemoTicket from(Map<String, Object> fields) {
        return new DemoTicket(
                (Integer) fields.get("number"),
                LocalDate.parse(text(fields, "created")),
                text(fields, "sender"),
                text(fields, "subject"),
                text(fields, "body"),
                text(fields, "solution"));
    }

    private static String text(Map<String, Object> fields, String name) {
        if (!(fields.get(name) instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException(
                    "Ticket " + fields.get("number") + " in " + FILE + " has no " + name);
        }
        return text.strip();
    }
}
