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
