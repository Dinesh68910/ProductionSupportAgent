package com.learning.supportagent.chat;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.learning.supportagent.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Uses the chat like a browser, with a temporary database. Each test's changes are undone. */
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
class ChatControllerTests {

    @Autowired
    private MockMvc browser;

    @Autowired
    private JdbcClient database;

    private final MockHttpSession session = new MockHttpSession();

    @Test
    void showsExampleQuestions() throws Exception {
        open(session).andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-current=\"true\"")))
                .andExpect(content().string(containsString("Which open tickets are high urgency?</button>")))
                .andExpect(content().string(not(containsString("class=\"exchange\""))));
    }

    /** With JavaScript, only the new part comes back. The next visit shows it inside the page. */
    @Test
    void answersWithoutReload() throws Exception {
        send(post("/chat").header("X-Requested-With", "fetch").param("topic", "SUMMARY"))
                .andExpect(status().isOk())
                .andExpect(content().string(stringContainsInOrder("How many tickets are there?", "<dt>Open</dt><dd>0</dd>",
                        "From the database - ")))
                .andExpect(content().string(not(containsString("<html"))));

        open(session).andExpect(content().string(stringContainsInOrder("<html", "id=\"latest\"",
                "How many tickets are there?")));
    }

    /** HTML in a question or a subject is shown as text and never runs. */
    @Test
    void answersWithReloadAndShowsHtmlAsText() throws Exception {
        database.sql("""
                INSERT INTO tickets (id, message_id, sender, subject, body, status, created_at)
                VALUES (7, '<7@example.com>', 'a@example.com', '<script>alert(1)</script>', 'x', 'NEW', now())
                """).update();
        send(post("/chat").param("question", "TKT-7")).andExpect(redirectedUrl("/chat#latest"));
        send(post("/chat").param("question", "<img src=x onerror=alert(2)>"));

        open(session).andExpect(content().string(stringContainsInOrder("href=\"/tickets/7\"",
                        "&lt;script&gt;alert(1)", "&lt;img src=x", "I cannot understand free questions yet.")))
                .andExpect(content().string(not(containsString("<script>alert"))))
                .andExpect(content().string(not(containsString("<img src=x"))));
    }

    @Test
    void refusesEmptyLongAndUnknownQuestions() throws Exception {
        send(post("/chat").param("question", "  ")).andExpect(status().isBadRequest());
        send(post("/chat").param("question", "x".repeat(501))).andExpect(status().isBadRequest());
        send(post("/chat").param("topic", "DELETE_ALL")).andExpect(status().isBadRequest());
        send(post("/chat").param("question", "x".repeat(500))).andExpect(status().isFound());
    }

    @Test
    void keepsConversationsApart() throws Exception {
        send(post("/chat").param("question", "my secret question"));

        open(new MockHttpSession()).andExpect(content().string(not(containsString("my secret question"))));
        open(session).andExpect(content().string(containsString("my secret question")));
        send(post("/chat/new")).andExpect(redirectedUrl("/chat"));
        open(session).andExpect(content().string(not(containsString("my secret question"))));
    }

    @Test
    void needsLoginAndCsrfToken() throws Exception {
        browser.perform(get("/chat")).andExpect(redirectedUrl("/login"));
        browser.perform(get("/js/chat.js")).andExpect(redirectedUrl("/login"));
        browser.perform(post("/chat").param("topic", "SUMMARY").with(user("a@example.com").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    private ResultActions open(MockHttpSession session) throws Exception {
        return browser.perform(get("/chat").session(session).with(user("dinesh@example.com").roles("ADMIN")));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return browser.perform(request.session(session).with(csrf())
                .with(user("dinesh@example.com").roles("ADMIN")));
    }
}
