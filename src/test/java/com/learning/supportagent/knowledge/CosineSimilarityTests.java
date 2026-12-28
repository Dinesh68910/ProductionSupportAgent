package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.CosineSimilarity;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Shows what cosine similarity is, with lists of only 2 numbers. You can draw them as arrows on paper:
 * the result tells how much two arrows point in the same direction.
 */
class CosineSimilarityTests {

    /** The third line has a longer arrow in the same direction: the length does not matter. */
    @ParameterizedTest(name = "({0},{1}) and ({2},{3}): {4}")
    @CsvSource({
            "1, 0,   1, 0,    1.0", // the same
            "1, 0,   0, 1,    0.0", // at a right angle: nothing in common
            "1, 1,   5, 5,    1.0", // the same direction
            "1, 0,   1, 1,    0.707", // half way between
            "1, 0,  -1, 0,   -1.0"  // the opposite direction
    })
    void comparesDirections(float a1, float a2, float b1, float b2, double expected) {
        float[] a = {a1, a2};
        float[] b = {b1, b2};

        assertThat(byHand(a, b)).isCloseTo(expected, within(0.001));
        assertThat(CosineSimilarity.between(Embedding.from(a), Embedding.from(b)))
                .isCloseTo(expected, within(0.001));
    }

    /** The same calculation as in LangChain4j. It works for 2 numbers and for 768. */
    private static double byHand(float[] a, float[] b) {
        double product = 0;
        double lengthA = 0;
        double lengthB = 0;
        for (int i = 0; i < a.length; i++) {
            product += a[i] * b[i];
            lengthA += a[i] * a[i];
            lengthB += b[i] * b[i];
        }
        return product / (Math.sqrt(lengthA) * Math.sqrt(lengthB));
    }
}
