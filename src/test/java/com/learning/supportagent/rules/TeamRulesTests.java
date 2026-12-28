package com.learning.supportagent.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.agent.Category;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Checks the rules in application.yml. */
class TeamRulesTests {

    /** A small Spring context that loads application.yml but starts no web server. */
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestConfig.class);

    /** Reading the rules already fails if a category has no team. */
    @Test
    void readsApplicationYml() {
        context.run(ctx -> assertThat(ctx.getBean(TeamRules.class).teamFor(Category.DATA))
                .isEqualTo("Database Team"));
    }

    @Test
    void teamCanBeReplaced() {
        context.withPropertyValues("team-rules.teams.DATA=Reports Team").run(ctx ->
                assertThat(ctx.getBean(TeamRules.class).teamFor(Category.DATA)).isEqualTo("Reports Team"));
    }

    /** The app does not start with a forgotten team. */
    @Test
    void refusesCategoryWithoutTeam() {
        context.withPropertyValues("team-rules.teams.BUG=").run(ctx ->
                assertThat(ctx).getFailure().rootCause().hasMessage("team-rules.teams.BUG must not be empty"));
    }

    @EnableConfigurationProperties(TeamRules.class)
    static class TestConfig {
    }
}
