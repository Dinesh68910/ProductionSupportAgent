package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.agent.AgentProperties;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.CosineSimilarity;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Compares sentences with the real embedding model. Skipped unless the test is started with
 * {@code -Dollama=true}. Needs no mailbox and no database.
 */
@EnabledIfSystemProperty(named = "ollama", matches = "true")
@SpringBootTest(classes = {EmbeddingModelConfig.class, TextEmbedder.class},
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnableConfigurationProperties(AgentProperties.class)
class RealEmbeddingTests {

    private static final String SAME_PROBLEM = "Policyholders see a white page with Bad Gateway when they renew by card";

    private static final List<String> SENTENCES = List.of(
            "The premium payment page shows 502 Bad Gateway",
            SAME_PROBLEM,
            "Customers can pay their premium online again",
            "Agent account is locked after a wrong password",
            "The daily claims report is empty",
            "How do I add a nominee to a life policy?",
            "You are invited to our lunch on Thursday");

    @Autowired
    private TextEmbedder embedder;

    private record Match(String text, double score) {
    }

    /** Finds the most similar sentences. Search for your own text with {@code "-Dquery=..."}. */
    @Test
    void ranksSentencesByMeaning() {
        String query = System.getProperty("query", "Customers cannot pay online");
        Embedding wanted = embedder.embedQuery(query);

        List<Match> matches = SENTENCES.stream()
                .map(text -> new Match(text, CosineSimilarity.between(wanted, embedder.embedDocument(text))))
                .sorted(Comparator.comparingDouble(Match::score).reversed())
                .toList();

        System.out.printf("%nEmbedding: %d numbers, starting with %s%nSearch: %s%n", wanted.dimension(),
                Arrays.toString(Arrays.copyOf(wanted.vector(), 4)), query);
        matches.forEach(match -> System.out.printf("  %.3f  %s%n", match.score(), match.text()));
        assertThat(wanted.dimension()).isEqualTo(768);
        if (System.getProperty("query") == null) {
            // It shares no important word with the search, but it beats the four other topics.
            assertThat(matches.subList(0, 3)).extracting(Match::text).contains(SAME_PROBLEM);
        }
    }
}
