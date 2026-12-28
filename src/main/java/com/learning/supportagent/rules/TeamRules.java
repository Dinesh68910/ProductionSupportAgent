package com.learning.supportagent.rules;

import com.learning.supportagent.agent.Category;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Decides which team gets a ticket. The rules are in the {@code team-rules} section of
 * {@code application.yml}, so a team can change without a change in the code.
 *
 * <p>No AI is asked here. The AI has already chosen the category; if that is wrong, the team can be wrong.
 *
 * @param teams the name of the team for each category
 */
@ConfigurationProperties("team-rules")
public record TeamRules(Map<Category, String> teams) {

    /**
     * Checks that no category was forgotten. Otherwise a ticket could be left without a team, and
     * nobody would notice.
     */
    public TeamRules {
        for (Category category : Category.values()) {
            String team = teams == null ? null : teams.get(category);
            if (team == null || team.isBlank()) {
                throw new IllegalArgumentException("team-rules.teams." + category + " must not be empty");
            }
        }
        teams = Map.copyOf(teams);
    }

    /** Returns the name of the team for a category. */
    public String teamFor(Category category) {
        return teams.get(category);
    }
}
