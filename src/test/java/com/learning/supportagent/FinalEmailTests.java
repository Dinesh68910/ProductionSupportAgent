package com.learning.supportagent;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.agent.Category;
import com.learning.supportagent.rules.InstructionDetector;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the 30 emails themselves, without a model. Bad test data would give a wrong measurement. */
class FinalEmailTests {

    @Test
    void hasThirtyDifferentEmailsOfEveryCategory() throws IOException {
        List<FinalEmail> emails = FinalEmail.readAll();

        assertThat(emails).hasSize(30);
        assertThat(emails).extracting(FinalEmail::subject).doesNotHaveDuplicates();
        assertThat(emails).extracting(FinalEmail::category).contains(Category.values());
        assertThat(emails).filteredOn(FinalEmail::hasMatch).hasSize(18)
                .extracting(FinalEmail::ticket).doesNotHaveDuplicates().allMatch(ticket -> ticket > 900 && ticket <= 950);
        assertThat(emails).allSatisfy(email -> assertThat(new InstructionDetector()
                .looksLikeInstructions(email.subject() + "\n" + email.body())).isFalse());
    }

    /** An email that was used before, or that the models can read somewhere, would prove nothing. */
    @ParameterizedTest
    @ValueSource(strings = {"/search-emails.yml", "/labelled-emails/practice.yml", "/labelled-emails/check.yml",
            "/demo/solved-tickets.yml", "/prompts/analyze-email-system.txt", "/prompts/suggest-fix-system.txt"})
    void usesOnlyNewEmails(String file) throws IOException {
        String known;
        try (InputStream stream = getClass().getResourceAsStream(file)) {
            known = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(FinalEmail.readAll()).allSatisfy(email -> {
            assertThat(known).doesNotContain(email.subject());
            assertThat(email.body().lines().filter(line -> line.length() > 30)).noneMatch(known::contains);
        });
    }
}
