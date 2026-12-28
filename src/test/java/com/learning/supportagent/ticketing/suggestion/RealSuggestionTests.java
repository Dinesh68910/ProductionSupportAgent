package com.learning.supportagent.ticketing.suggestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.agent.ChatModelConfig;
import com.learning.supportagent.knowledge.EmbeddingModelConfig;
import com.learning.supportagent.knowledge.JavaSimilarTicketSearch;
import com.learning.supportagent.knowledge.SearchEmail;
import com.learning.supportagent.knowledge.TextEmbedder;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.rules.InstructionDetector;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.demo.DemoTicketLoader;
import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/**
 * Suggests fixes with both real models and the 50 demo tickets, in a temporary PostgreSQL. Skipped
 * unless the test is started with {@code -Dollama=true}.
 */
@EnabledIfSystemProperty(named = "ollama", matches = "true")
@DataJpaTest(showSql = false, properties = { // the SQL would hide the results
        "inbox.enabled=false",
        "demo.solved-tickets=true",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, EmbeddingModelConfig.class, ChatModelConfig.class, TextEmbedder.class,
        TicketIndexer.class, JavaSimilarTicketSearch.class, DemoTicketLoader.class,
        InstructionDetector.class, FixSuggester.class})
@EnableConfigurationProperties(AgentProperties.class)
class RealSuggestionTests {

    @Autowired
    private DemoTicketLoader demoTickets;

    @Autowired
    private TicketIndexer indexer;

    @Autowired
    private FixSuggester suggester;

    @BeforeEach
    void loadTickets() throws IOException {
        demoTickets.run(null);
        indexer.indexNew();
    }

    /** Suggests a fix for one email. Use your own with {@code "-Dsubject=..." "-Dbody=..."}. */
    @Test
    void suggestsFix() {
        String subject = System.getProperty("subject", "Renewal payments failing on website");
        String body = System.getProperty("body", """
                Policyholders tell us that the website breaks when they try to renew. After choosing
                the card, only a white page with "Bad Gateway" appears.""");

        System.out.printf("%nNew email: %s%n%s%n%n", subject, body);
        print(suggest(subject, body));
    }

    /**
     * Asks for the emails in {@code search-emails.yml}, and counts how often the model used the right old
     * ticket. Whether the text of the fix is right must be judged by a person. Takes about two minutes.
     */
    @Test
    void measuresSuggestions() throws IOException {
        int rightTicket = 0;
        int withMatch = 0;
        int rightlyNothing = 0;
        int withoutMatch = 0;
        int refused = 0;
        for (SearchEmail email : SearchEmail.readAll()) {
            Optional<Suggestion> fix;
            try {
                fix = suggest(email.subject(), email.body());
            } catch (IllegalStateException e) { // the model named a ticket that it was not given
                refused++;
                System.out.printf("%nREFUSED  %s%n  %s%n", email.subject(), e.getMessage());
                fix = Optional.empty();
            }
            boolean right = email.hasMatch()
                    ? fix.isPresent() && fix.get().source().ticket().getNumber().equals("TKT-" + email.ticket())
                    : fix.isEmpty();
            System.out.printf("%n%s  %s (right: %s)%n", right ? "right" : "WRONG", email.subject(),
                    email.hasMatch() ? "TKT-" + email.ticket() : "nothing");
            print(fix);
            if (email.hasMatch()) {
                withMatch++;
                rightTicket += right ? 1 : 0;
            } else {
                withoutMatch++;
                rightlyNothing += right ? 1 : 0;
            }
        }
        System.out.printf("%nResult: right old ticket %d of %d, rightly no suggestion %d of %d, "
                + "refused sources %d%n", rightTicket, withMatch, rightlyNothing, withoutMatch, refused);
        assertThat(rightTicket).isGreaterThanOrEqualTo(withMatch * 6 / 10); // notices a much worse prompt
    }

    private Optional<Suggestion> suggest(String subject, String body) {
        return suggester.suggest(new Ticket("<new@example.com>", "user@example.com", subject, body));
    }

    private static void print(Optional<Suggestion> fix) {
        System.out.println(fix.map(found -> String.format("  From %s (score %.2f): %s",
                found.source().ticket().getNumber(), found.source().score(), found.fix()))
                .orElse("  No similar solved ticket, so the model was not asked."));
    }
}
