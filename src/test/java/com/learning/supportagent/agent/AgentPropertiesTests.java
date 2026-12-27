package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Checks that {@link AgentProperties} is filled from application.yml and rejects bad values. */
class AgentPropertiesTests {

    /** A small Spring context that loads application.yml but starts no web server. */
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestConfig.class);

    /** The values in application.yml arrive in the Java object. */
    @Test
    void readsApplicationYml() {
        context.run(ctx -> {
            AgentProperties properties = ctx.getBean(AgentProperties.class);
            assertThat(properties.ai().temperature()).isZero();
            assertThat(properties.ai().timeout()).isEqualTo(Duration.ofMinutes(2));
            assertThat(properties.ai().embeddingModel()).isEqualTo("nomic-embed-text");
            assertThat(properties.analysis()).isEqualTo(new AgentProperties.Analysis(3, Duration.ofMinutes(1)));
            assertThat(properties.search().maxResults()).isEqualTo(5);
        });
    }

    /** CHAT_MODEL changes the model without changing code. */
    @Test
    void chatModelCanBeReplaced() {
        context.withPropertyValues("CHAT_MODEL=qwen3.5:4b").run(ctx ->
                assertThat(ctx.getBean(AgentProperties.class).ai().chatModel()).isEqualTo("qwen3.5:4b"));
    }

    /** An impossible score is refused. */
    @Test
    void rejectsScoreAboveOne() {
        assertThatThrownBy(() -> new AgentProperties.Search(5, 1.5))
                .hasMessageContaining("agent.search.min-score");
    }

    @Test
    void rejectsZeroTries() {
        assertThatThrownBy(() -> new AgentProperties.Analysis(0, Duration.ofMinutes(1)))
                .hasMessageContaining("agent.analysis.max-tries");
    }

    /** Without a time limit, a hanging model would block the agent for ever. */
    @Test
    void rejectsMissingTimeout() {
        assertThatThrownBy(() -> new AgentProperties.Ai("http://localhost", "chat", "embedding", 0, null))
                .hasMessageContaining("agent.ai.timeout");
    }

    @EnableConfigurationProperties(AgentProperties.class)
    static class TestConfig {
    }
}
