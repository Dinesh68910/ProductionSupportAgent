package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.rules.InstructionDetector;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the test emails themselves, without a model. Bad test data would give a wrong measurement. */
class LabelledEmailTests {

    @ParameterizedTest
    @ValueSource(strings = {"practice", "check"})
    void coversEveryCategory(String set) throws IOException {
        assertThat(LabelledEmail.read(set)).hasSizeGreaterThanOrEqualTo(10)
                .allSatisfy(email -> assertThat(new InstructionDetector()
                        .looksLikeInstructions(email.subject() + "\n" + email.body())).isFalse())
                .extracting(LabelledEmail::category).contains(Category.values());
    }

    /** An email whose answer is already in the prompt would prove nothing. */
    @ParameterizedTest
    @ValueSource(strings = {"practice", "check"})
    void neverUsesTestEmailsAsExamples(String set) throws IOException {
        String prompt = new String(getClass().getResourceAsStream("/prompts/analyze-email-system.txt")
                .readAllBytes(), StandardCharsets.UTF_8);

        assertThat(LabelledEmail.read(set)).allSatisfy(email -> {
            assertThat(prompt).doesNotContain(email.subject());
            assertThat(email.body().lines().filter(line -> line.length() > 20))
                    .noneMatch(prompt::contains);
        });
    }

    @Test
    void comparesErrors() {
        LabelledEmail withError = new LabelledEmail("x", "x", Category.BUG, Urgency.LOW, "ERR-1");
        LabelledEmail without = new LabelledEmail("x", "x", Category.BUG, Urgency.LOW, "");
        TicketAnalysis found = new TicketAnalysis(Category.BUG, Urgency.LOW, "err-1: failed", "x");
        TicketAnalysis nothing = new TicketAnalysis(Category.BUG, Urgency.LOW, "none", "x");

        assertThat(withError.hasRightError(found)).isTrue();
        assertThat(withError.hasRightError(nothing)).isFalse();
        assertThat(without.hasRightError(found)).isFalse();
        assertThat(without.hasRightError(nothing)).isTrue();
    }
}
