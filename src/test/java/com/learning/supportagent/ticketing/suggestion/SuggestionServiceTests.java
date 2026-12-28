package com.learning.supportagent.ticketing.suggestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.learning.supportagent.TestDatabase;
import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.agent.Category;
import com.learning.supportagent.knowledge.SimilarTicket;
import com.learning.supportagent.knowledge.TicketIndexer;
import com.learning.supportagent.rules.TeamRules;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketChangeRefusedException;
import com.learning.supportagent.ticketing.TicketForm;
import com.learning.supportagent.ticketing.TicketRepository;
import com.learning.supportagent.ticketing.TicketService;
import com.learning.supportagent.ticketing.TicketStatus;
import com.learning.supportagent.ticketing.analysis.SavedAnalysisRepository;
import com.learning.supportagent.ticketing.login.AppUser;
import com.learning.supportagent.ticketing.login.AppUserRepository;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tests which tickets get a suggestion, and what is saved. The suggester is a fake. Every change is
 * really saved, as in the running app, so the tests clean up themselves.
 */
@DataJpaTest(properties = {
        "inbox.enabled=false",
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use TestDatabase
@Import({TestDatabase.class, TicketService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SuggestionServiceTests {

    private static final Ticket OLD_TICKET = mock(Ticket.class);
    private static final Optional<Suggestion> FIX =
            Optional.of(new Suggestion(new SimilarTicket(OLD_TICKET, 0.76), "Check if the disk is full."));

    @Autowired
    private SavedSuggestionRepository suggestions;

    /** The team of OUTAGE is called "Team OUTAGE", and so on. */
    private static final TeamRules TEAMS = new TeamRules(Arrays.stream(Category.values())
            .collect(Collectors.toMap(Function.identity(), category -> "Team " + category)));

    @Autowired
    private SavedAnalysisRepository analyses;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private JdbcClient database;

    @Autowired
    private AppUserRepository users;

    @Autowired
    private PlatformTransactionManager transactions;

    private final FixSuggester suggester = mock(FixSuggester.class);
    private final TicketIndexer indexer = mock(TicketIndexer.class);
    private Ticket ticket;

    @BeforeEach
    void createTicket() {
        ticket = ticketService.create("<1@example.com>", "asha@example.com", "Payment", "Error 502");
        when(indexer.isUpToDate()).thenReturn(true);
        when(OLD_TICKET.getNumber()).thenReturn("TKT-924");
    }

    @AfterEach
    void deleteAll() {
        database.sql("DELETE FROM ticket_analyses").update();
        tickets.deleteAll();
        users.deleteAll();
    }

    @Test
    void savesSuggestionAndAsksOnlyOnce() {
        analyzed("DONE");
        when(suggester.suggest(any())).thenReturn(FIX);

        run(Duration.ZERO, 3);

        assertThat(saved().getState()).isEqualTo(SuggestionState.SUGGESTED);
        assertThat(saved().getSourceTicket()).isEqualTo("TKT-924");
        assertThat(saved().getScore()).isEqualTo(0.76);
        assertThat(saved().getFix()).isEqualTo("Check if the disk is full.");
        assertThat(saved().getTeam()).isNull();
        verify(suggester, times(1)).suggest(any());
    }

    @Test
    void givesTicketToTeamWhenNothingIsSimilar() {
        analyzed("DONE");
        when(suggester.suggest(any())).thenReturn(Optional.empty());

        run(Duration.ZERO, 3);

        assertThat(saved().getState()).isEqualTo(SuggestionState.NO_MATCH);
        assertThat(saved().getTeam()).isEqualTo("Team OUTAGE");
        verify(suggester, times(1)).suggest(any());
    }

    /** Not analyzed yet, or in manual review because the email looks harmful. */
    @Test
    void waitsForAnalysis() {
        run(Duration.ZERO, 1);
        analyzed("MANUAL_REVIEW");
        run(Duration.ZERO, 1);

        verifyNoInteractions(suggester);
    }

    /** With the real model, a "thank you" got a repair suggestion before this rule. */
    @Test
    void givesEmailWithoutProblemToTeamWithoutAskingTheAi() {
        analyzed("DONE", "OTHER");

        run(Duration.ZERO, 1);

        verifyNoInteractions(suggester);
        assertThat(saved().getTeam()).isEqualTo("Team OTHER");
    }

    @Test
    void ignoresResolvedTicket() {
        analyzed("DONE");
        ticketService.update(ticket.getId(), new TicketForm(0, TicketStatus.RESOLVED, null, "Restarted it"));

        run(Duration.ZERO, 1);

        verifyNoInteractions(suggester);
    }

    /** Otherwise "no match" would be saved for ever, only because the search was not ready. */
    @Test
    void waitsUntilSolvedTicketsCanBeFound() {
        analyzed("DONE");
        when(indexer.isUpToDate()).thenReturn(false);

        run(Duration.ZERO, 1);

        verifyNoInteractions(suggester);
        assertThat(suggestions.count()).isZero();
    }

    @Test
    void triesAgainLaterAndGivesUpAfterLastTry() {
        analyzed("DONE");
        when(suggester.suggest(any())).thenThrow(new RuntimeException("Ollama is off"));

        run(Duration.ofMinutes(1), 2);
        assertThat(saved().getState()).isEqualTo(SuggestionState.WAITING);
        assertThat(saved().getTeam()).isNull();
        verify(suggester, times(1)).suggest(any()); // the pause is not over

        database.sql("UPDATE ticket_suggestions SET next_try_at = now()").update();
        run(Duration.ZERO, 5);

        assertThat(saved().getState()).isEqualTo(SuggestionState.FAILED);
        assertThat(saved().getTeam()).isEqualTo("Team OUTAGE");
        verify(suggester, times(3)).suggest(any());
    }

    @Test
    void savesWhoApproved() {
        AppUser dinesh = users.save(new AppUser("dinesh@example.com", "Dinesh", "hash"));
        suggestFix();

        decide(Decision.APPROVED, dinesh);

        assertThat(saved().getDecision()).isEqualTo(Decision.APPROVED);
        assertThat(saved().getDecidedBy().getName()).isEqualTo("Dinesh");
        assertThat(saved().getDecidedAt()).isNotNull();
        assertThat(saved().getTeam()).isNull();
        assertThat(saved().getFix()).isEqualTo("Check if the disk is full.");
    }

    /** The rejected fix stays, so we can see later how good the AI was. */
    @Test
    void givesTicketToTeamAfterRejection() {
        AppUser roja = users.save(new AppUser("roja@example.com", "Roja", "hash"));
        suggestFix();

        decide(Decision.REJECTED, roja);
        run(Duration.ZERO, 1);

        assertThat(saved().getTeam()).isEqualTo("Team OUTAGE");
        assertThat(saved().getFix()).isEqualTo("Check if the disk is full.");
        verify(suggester, times(1)).suggest(any()); // the AI does not try again
    }

    @Test
    void refusesDecisionWithoutFix() {
        AppUser dinesh = users.save(new AppUser("dinesh@example.com", "Dinesh", "hash"));
        assertThatThrownBy(() -> decide(Decision.APPROVED, dinesh)).hasMessageContaining("no suggested fix");

        analyzed("DONE", "OTHER");
        run(Duration.ZERO, 1);
        assertThatThrownBy(() -> decide(Decision.APPROVED, dinesh)).hasMessageContaining("no suggested fix");
    }

    /** Both press a button at the same moment. Exactly one decision is saved. */
    @Test
    void acceptsOnlyOneOfTwoDecisions() throws Exception {
        AppUser dinesh = users.save(new AppUser("dinesh@example.com", "Dinesh", "hash"));
        AppUser roja = users.save(new AppUser("roja@example.com", "Roja", "hash"));
        suggestFix();

        List<Callable<Boolean>> clicks = List.of(
                () -> accepted(Decision.APPROVED, dinesh), () -> accepted(Decision.REJECTED, roja));
        ExecutorService browsers = Executors.newFixedThreadPool(2);
        try {
            int accepted = 0;
            for (Future<Boolean> click : browsers.invokeAll(clicks)) {
                accepted += click.get() ? 1 : 0;
            }
            assertThat(accepted).isEqualTo(1);
        } finally {
            browsers.shutdown();
        }
    }

    private boolean accepted(Decision decision, AppUser person) {
        try {
            decide(decision, person);
            return true;
        } catch (TicketChangeRefusedException e) {
            return false;
        }
    }

    private void suggestFix() {
        analyzed("DONE");
        when(suggester.suggest(any())).thenReturn(FIX);
        run(Duration.ZERO, 1);
    }

    /** Spring starts this transaction in the app; here the service is created by hand. */
    private void decide(Decision decision, AppUser person) {
        new TransactionTemplate(transactions).executeWithoutResult(
                status -> service(Duration.ZERO).decide(ticket, decision, person));
    }

    private SuggestionService service(Duration retryDelay) {
        return new SuggestionService(suggester, suggestions, analyses, indexer, TEAMS,
                new AgentProperties(null, new AgentProperties.Analysis(3, retryDelay), null));
    }

    /** Lets the timer "tick" several times. */
    private void run(Duration retryDelay, int times) {
        SuggestionService service = service(retryDelay);
        for (int i = 0; i < times; i++) {
            service.suggestNext();
        }
    }

    private void analyzed(String state) {
        analyzed(state, state.equals("DONE") ? "OUTAGE" : null);
    }

    private void analyzed(String state, String category) {
        database.sql("INSERT INTO ticket_analyses (ticket_id, state, failures, category) VALUES (?, ?, 0, ?)")
                .params(ticket.getId(), state, category).update();
    }

    private SavedSuggestion saved() {
        return suggestions.findById(ticket.getId()).orElseThrow();
    }
}
