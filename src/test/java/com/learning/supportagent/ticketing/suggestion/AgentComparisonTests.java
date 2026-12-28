package com.learning.supportagent.ticketing.suggestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.agent.ChatModelConfig;
import com.learning.supportagent.agent.SuggestedFix;
import com.learning.supportagent.knowledge.EmbeddingModelConfig;
import com.learning.supportagent.knowledge.JavaSimilarTicketSearch;
import com.learning.supportagent.knowledge.SearchEmail;
import com.learning.supportagent.knowledge.TextEmbedder;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.rules.InstructionDetector;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.demo.DemoTicketLoader;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.Result;
import java.io.IOException;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/**
 * Compares two ways to suggest a fix, with both real models, the 25 test emails and the 50 demo tickets:
 * our workflow, where Java decides every step, and an agent, where the model decides. Takes two to three
 * minutes. Skipped unless the test is started with {@code -Dollama=true}.
 */
@EnabledIfSystemProperty(named = "ollama", matches = "true")
@DataJpaTest(showSql = false, properties = { // the SQL would hide the results
        "inbox.enabled=false",
        "demo.solved-tickets=true",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, EmbeddingModelConfig.class, ChatModelConfig.class, TextEmbedder.class,
        TicketIndexer.class, JavaSimilarTicketSearch.class, DemoTicketLoader.class,
        InstructionDetector.class, FixSuggester.class})
@EnableConfigurationProperties(AgentProperties.class)
class AgentComparisonTests {

    private static final Pattern TICKET_NUMBER = Pattern.compile("\\bTKT-\\d+\\b");

    @Autowired
    private DemoTicketLoader demoTickets;

    @Autowired
    private TicketIndexer indexer;

    @Autowired
    private FixSuggester workflow;

    @Autowired
    private ChatModel model;

    /** What one of the two ways did. */
    private static class Score {
        private int rightTicket;
        private int rightlyNothing;
        private int noAnswer;
        private int refused;
        private long millis;

        /** Counts one answer. "Nothing" means that no ticket is named. */
        private boolean add(SearchEmail email, List<String> named, long started) {
            millis += System.currentTimeMillis() - started;
            boolean right = named.equals(email.hasMatch() ? List.of("TKT-" + email.ticket()) : List.of());
            if (right && email.hasMatch()) {
                rightTicket++;
            } else if (right) {
                rightlyNothing++;
            }
            return right;
        }
    }

    @Test
    void comparesAgentWithWorkflow() throws IOException {
        demoTickets.run(null);
        indexer.indexNew();
        FixAgent agent = FixAgent.create(model, new TicketSearchTool(workflow));
        workflow.suggest(ticket("Error 502", "The payment page is down")); // loads both models
        Score workflowScore = new Score();
        Score agentScore = new Score();
        int withoutSearch = 0;
        List<SearchEmail> emails = SearchEmail.readAll();
        for (SearchEmail email : emails) {
            Ticket ticket = ticket(email.subject(), email.body());
            System.out.printf("%n%s (right: %s)%n", email.subject(),
                    email.hasMatch() ? "TKT-" + email.ticket() : "nothing");

            long started = System.currentTimeMillis();
            try {
                List<String> named = workflow.suggest(ticket).map(SuggestedFix::ticket).stream().toList();
                boolean right = workflowScore.add(email, named, started);
                System.out.printf("  %s workflow: %s%n", right ? "right" : "WRONG", named);
            } catch (RuntimeException e) {
                workflowScore.millis += System.currentTimeMillis() - started;
                workflowScore.noAnswer++;
                System.out.println("  WRONG workflow, no answer: " + e.getMessage());
            }

            started = System.currentTimeMillis();
            try {
                Result<String> answer = agent.suggest(
                        FixSuggester.prepare(TicketIndexer.textOf(ticket), FixSuggester.MAX_PROBLEM_LENGTH));
                List<String> named = numbersIn(answer.content()).distinct().toList();
                List<String> found = answer.toolExecutions().stream().flatMap(call -> numbersIn(call.result())).toList();
                boolean refused = !found.containsAll(named);
                // The same rule as in the workflow: a ticket that was not found cannot be the source.
                boolean right = agentScore.add(email, refused ? List.of() : named, started);
                agentScore.refused += refused ? 1 : 0;
                withoutSearch += answer.toolExecutions().isEmpty() ? 1 : 0;
                System.out.printf("  %s agent%s: %s%n", right ? "right" : "WRONG", refused ? " (refused by the check)" : "",
                        answer.content().replace('\n', ' '));
                answer.toolExecutions().forEach(call -> System.out.printf("        asked for %s, got %s%n",
                        call.request().arguments().replace('\n', ' '),
                        numbersIn(call.result()).toList()));
            } catch (RuntimeException e) {
                agentScore.millis += System.currentTimeMillis() - started;
                agentScore.noAnswer++;
                System.out.println("  WRONG agent, no answer: " + e.getMessage());
            }
        }
        long withMatch = emails.stream().filter(SearchEmail::hasMatch).count();
        print("workflow", workflowScore, withMatch, emails.size());
        print("agent", agentScore, withMatch, emails.size());
        System.out.printf("The agent answered without searching: %d%n", withoutSearch);
        assertThat(workflowScore.rightTicket).isGreaterThanOrEqualTo((int) withMatch * 6 / 10);
    }

    private static Stream<String> numbersIn(String text) {
        return TICKET_NUMBER.matcher(text).results().map(MatchResult::group);
    }

    private static void print(String name, Score score, long withMatch, int all) {
        System.out.printf("%nResult %s: right old ticket %d of %d, rightly nothing %d of %d, no answer %d, "
                        + "refused by the check %d, "
                        + "%.1f seconds per email%n", name, score.rightTicket, withMatch, score.rightlyNothing,
                all - withMatch, score.noAnswer, score.refused, score.millis / 1000.0 / all);
    }

    private static Ticket ticket(String subject, String body) {
        return new Ticket("<new@example.com>", "user@example.com", subject, body);
    }
}
