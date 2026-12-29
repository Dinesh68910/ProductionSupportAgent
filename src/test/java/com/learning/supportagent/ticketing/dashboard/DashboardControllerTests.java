package com.learning.supportagent.ticketing.dashboard;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.learning.supportagent.TestDatabase;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Opens the dashboard like a browser, with a temporary database. Each test's changes are undone. */
@SpringBootTest(properties = {
        "inbox.enabled=false",
        "agent.analysis.enabled=false",
        "agent.index.enabled=false",
        "agent.suggestion.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password",
        "DB_PASSWORD=not-a-real-password"
})
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Transactional
class DashboardControllerTests {

    @Autowired
    private MockMvc browser;

    @Autowired
    private JdbcClient database;

    /** Right after the installation there is nothing to count or to divide by. */
    @Test
    void opensWithoutAnyTicket() throws Exception {
        open().andExpect(status().isOk())
                .andExpect(content().string(containsString("Nothing urgent at the moment.")))
                .andExpect(content().string(containsString("Every open ticket has a person.")))
                .andExpect(content().string(containsString("No new tickets in this time.")))
                .andExpect(content().string(containsString("The AI has not finished a ticket yet.")))
                .andExpect(content().string(containsString("Nobody has decided about a fix yet.")))
                .andExpect(content().string(containsString("The AI has not analyzed a ticket yet.")))
                .andExpect(content().string(not(containsString("class=\"shares\""))));
    }

    /** The chart shows 30 days at first, and the button of the shown period is marked. */
    @Test
    void changesPeriodOfChart() throws Exception {
        add(1, "NEW", "Portal down");

        open().andExpect(content().string(containsString("aria-current=\"true\">30 days</a>")))
                .andExpect(content().string(stringContainsInOrder(Collections.nCopies(30, "class=\"dot\""))))
                .andExpect(content().string(containsString("1 in this time. Busiest: ")));
        open("?period=MONTHS_12").andExpect(content().string(containsString("aria-current=\"true\">12 months</a>")))
                .andExpect(content().string(not(stringContainsInOrder(Collections.nCopies(13, "class=\"dot\"")))));
        open("?period=100").andExpect(status().isBadRequest());
    }

    @Test
    void showsWhatAiDid() throws Exception {
        for (int id = 1; id <= 3; id++) {
            add(id, "NEW", "Portal down");
            database.sql("INSERT INTO ticket_analyses (ticket_id, state, failures, category) "
                    + "VALUES (:id, 'DONE', 0, 'OUTAGE')").param("id", id).update();
            database.sql("INSERT INTO ticket_suggestions (ticket_id, state, failures) VALUES (:id, :state, 0)")
                    .param("id", id).param("state", id == 3 ? "NO_MATCH" : "SUGGESTED").update();
        }

        open().andExpect(content().string(stringContainsInOrder("Fix suggested", "<strong>2</strong> <span>67%</span>",
                        "Given to a team", "<strong>1</strong> <span>33%</span>")))
                .andExpect(content().string(containsString("<dt>Still open</dt><dd>2</dd>")))
                .andExpect(content().string(stringContainsInOrder("<dt>Outage</dt>", "<strong>3</strong>",
                        "width: 100%")));
    }

    /** A status without tickets has no bar. HTML in a subject is shown as text and never runs. */
    @Test
    void showsNumbersAndTickets() throws Exception {
        add(1, "NEW", "<script>alert(1)</script>");
        add(2, "NEW", "Portal down");
        add(3, "RESOLVED", "Old problem");
        database.sql("INSERT INTO ticket_analyses (ticket_id, state, failures, urgency) VALUES (1, 'DONE', 0, 'HIGH')")
                .update();

        open().andExpect(content().string(containsString("class=\"bar NEW\">67%</span>")))
                .andExpect(content().string(containsString("class=\"bar RESOLVED\">33%</span>")))
                .andExpect(content().string(not(containsString("bar IN_PROGRESS"))))
                .andExpect(content().string(containsString("<dt>Open tickets</dt><dd>2</dd>")))
                .andExpect(content().string(containsString("2 open tickets have no person yet.")))
                .andExpect(content().string(containsString("href=\"/tickets/1\"")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)")))
                .andExpect(content().string(not(containsString("<script>"))))
                .andExpect(content().string(not(containsString("Portal down")))); // not urgent
    }

    private void add(int id, String status, String subject) {
        database.sql("""
                INSERT INTO tickets (id, message_id, sender, subject, body, status, created_at)
                VALUES (:id, :message, 'a@example.com', :subject, 'x', :status, now())
                """).param("id", id).param("message", "<" + id + "@example.com>")
                .param("subject", subject).param("status", status).update();
    }

    private ResultActions open() throws Exception {
        return open("");
    }

    private ResultActions open(String parameters) throws Exception {
        return browser.perform(get("/dashboard" + parameters).with(user("dinesh@example.com").roles("ADMIN")));
    }
}
