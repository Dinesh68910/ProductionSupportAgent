package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Asks the real model in Ollama. Skipped unless the test is started with {@code -Dollama=true},
 * because it is slow and needs Ollama. Starts only the AI classes: no mailbox and no database.
 */
@EnabledIfSystemProperty(named = "ollama", matches = "true")
@SpringBootTest(classes = {ChatModelConfig.class, HelloModel.class},
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnableConfigurationProperties(AgentProperties.class)
class RealModelTests {

    @Autowired
    private HelloModel helloModel;

    @Autowired
    private EmailAnalyst analyst;

    /** Analyzes one email. The record already checks the form of the answer; step 7.6 measures how good the answers are. */
    @Test
    void analyzesEmail() {
        String subject = System.getProperty("subject", "Payment page down");
        String body = System.getProperty("body", """
                Hello team,

                The payment page shows error 502 since 10:15.
                Customers cannot pay.

                Regards,
                Meena""");

        TicketAnalysis analysis = analyst.analyze(subject, body);

        System.out.printf("Email: %s%n%s%n%nCategory: %s%nUrgency:  %s%nError:    %s%nSummary:  %s%n",
                subject, body, analysis.category(), analysis.urgency(), analysis.error(), analysis.summary());
        assertThat(analysis.summary()).isNotBlank();
    }

    /** Asks the same question twice. The first call can be slower, because Ollama loads the model. */
    @Test
    void answersQuestion() {
        String question = System.getProperty("question",
                "What does HTTP error 502 mean? Answer in one sentence.");
        System.out.println("Question: " + question);
        for (int call = 1; call <= 2; call++) {
            ModelAnswer answer = helloModel.ask(question);
            System.out.printf("Call %d: %s%n        %d tokens in, %d tokens out, %.1f seconds%n", call,
                    answer.text(), answer.tokensIn(), answer.tokensOut(), answer.time().toMillis() / 1000.0);
            assertThat(answer.text()).isNotBlank();
            assertThat(answer.tokensOut()).isPositive();
        }
    }
}
