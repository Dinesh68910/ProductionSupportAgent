package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.demo.DemoTicketLoader;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/**
 * Searches the 50 demo tickets with the real embedding model, in a temporary PostgreSQL. Skipped unless
 * the test is started with {@code -Dollama=true}.
 */
@EnabledIfSystemProperty(named = "ollama", matches = "true")
@DataJpaTest(showSql = false, properties = { // the SQL would hide the results
        "inbox.enabled=false",
        "demo.solved-tickets=true",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, EmbeddingModelConfig.class, TextEmbedder.class, TicketIndexer.class,
        JavaSimilarTicketSearch.class, DemoTicketLoader.class})
@EnableConfigurationProperties(AgentProperties.class)
class RealSearchTests {

    @Autowired
    private DemoTicketLoader demoTickets;

    @Autowired
    private TicketIndexer indexer;

    @Autowired
    private SimilarTicketSearch search;

    @Autowired
    private TextEmbedder embedder;

    @Autowired
    private TicketEmbeddingRepository embeddings;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private AgentProperties properties;

    @BeforeEach
    void loadTickets() throws IOException {
        demoTickets.run(null);
        indexer.indexNew();
    }

    /** The "Done when" check of Task 8. Search for your own text with {@code "-Dquery=..."}. */
    @Test
    void findsOldPaymentTicket() {
        String query = System.getProperty("query", "error 502");

        List<SimilarTicket> found = search.findSimilar(query);

        System.out.printf("%nSearch: %s%n", query);
        found.forEach(match -> System.out.printf("  %.3f  %s %s%n         Solution: %s%n", match.score(),
                match.ticket().getNumber(), match.ticket().getSubject(),
                match.ticket().getSolution().replace("\n", " ")));
        if (found.isEmpty()) {
            System.out.println("  No solved ticket is similar enough.");
        }
        if (System.getProperty("query") == null) {
            assertThat(found.get(0).ticket().getNumber()).isEqualTo("TKT-924");
        }
    }

    /** Prints what different minimum scores would do with the emails in {@code search-emails.yml}. */
    @Test
    void measuresMinScore() throws IOException {
        // Without a minimum score, so that each email gets its best five.
        SimilarTicketSearch all = new JavaSimilarTicketSearch(embedder, embeddings, tickets,
                new AgentProperties(properties.ai(), null, new AgentProperties.Search(5, 0)));
        List<SearchEmail> emails = SearchEmail.readAll();
        List<List<SimilarTicket>> results = emails.stream().map(email -> all.findSimilar(email.text())).toList();

        System.out.println();
        for (int i = 0; i < emails.size(); i++) {
            SearchEmail email = emails.get(i);
            List<SimilarTicket> found = results.get(i);
            int place = placeOfRightTicket(email, found, 0);
            System.out.printf("%-42s %-14s best %.3f %s%n", email.subject(),
                    !email.hasMatch() ? "no match" : place == 0 ? "NOT IN TOP 5" : "place " + place,
                    found.get(0).score(), found.get(0).ticket().getSubject());
        }

        System.out.printf("%n%-10s %-14s %-14s %-24s%n", "min-score", "right first", "right found",
                "wrongly found something");
        for (double minScore : new double[] {0.55, 0.6, 0.625, 0.65, 0.675, 0.7, 0.75}) {
            int first = 0;
            int anywhere = 0;
            int wrong = 0;
            for (int i = 0; i < emails.size(); i++) {
                int place = placeOfRightTicket(emails.get(i), results.get(i), minScore);
                first += place == 1 ? 1 : 0;
                anywhere += place > 0 ? 1 : 0;
                wrong += !emails.get(i).hasMatch() && results.get(i).get(0).score() >= minScore ? 1 : 0;
            }
            long withMatch = emails.stream().filter(SearchEmail::hasMatch).count();
            System.out.printf("%-10s %-14s %-14s %-24s%n", minScore, first + " of " + withMatch,
                    anywhere + " of " + withMatch, wrong + " of " + (emails.size() - withMatch));
        }
        assertThat(results).hasSameSizeAs(emails);
    }

    /** Returns 1 to 5, or 0 if the right ticket is missing or below the minimum score. */
    private static int placeOfRightTicket(SearchEmail email, List<SimilarTicket> found, double minScore) {
        for (int i = 0; i < found.size(); i++) {
            if (found.get(i).ticket().getId() == email.ticket() && found.get(i).score() >= minScore) {
                return i + 1;
            }
        }
        return 0;
    }
}
