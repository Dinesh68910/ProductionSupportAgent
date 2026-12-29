package com.learning.supportagent.chat;

import com.learning.supportagent.chat.ChatAnswer.Fact;
import com.learning.supportagent.chat.ChatAnswer.Source;
import com.learning.supportagent.chat.TicketFinder.Found;
import com.learning.supportagent.ticketing.Ticket;
import com.learning.supportagent.ticketing.TicketService;
import com.learning.supportagent.ticketing.TicketStatus;
import com.learning.supportagent.ticketing.analysis.AnalysisService;
import com.learning.supportagent.ticketing.analysis.AnalysisState;
import com.learning.supportagent.ticketing.dashboard.DashboardService;
import com.learning.supportagent.ticketing.dashboard.Decisions;
import com.learning.supportagent.ticketing.dashboard.KeyNumbers;
import com.learning.supportagent.ticketing.suggestion.Decision;
import com.learning.supportagent.ticketing.suggestion.SavedSuggestion;
import com.learning.supportagent.ticketing.suggestion.SuggestionService;
import com.learning.supportagent.ticketing.suggestion.SuggestionState;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Answers the questions of the chat. It only reads what is saved: no AI is asked and nothing changes.
 * All numbers come from the database, so they are always the same as on the dashboard.
 */
@Service
public class ChatService {

    static final String NOT_UNDERSTOOD = "I cannot understand free questions yet. "
            + "Please choose a question below, or type only a ticket number such as TKT-1001.";

    /** The whole text is a ticket number, such as {@code TKT-1001} or {@code 1001}. */
    private static final Pattern TICKET_NUMBER = Pattern.compile("(TKT-)?\\d+", Pattern.CASE_INSENSITIVE);

    private final TicketFinder finder;
    private final TicketService tickets;
    private final AnalysisService analyses;
    private final SuggestionService suggestions;
    private final DashboardService dashboard;

    public ChatService(TicketFinder finder, TicketService tickets, AnalysisService analyses,
                       SuggestionService suggestions, DashboardService dashboard) {
        this.finder = finder;
        this.tickets = tickets;
        this.analyses = analyses;
        this.suggestions = suggestions;
        this.dashboard = dashboard;
    }

    /**
     * Answers a typed question. For now it understands ticket numbers and the exact example questions.
     *
     * @param question what the person typed
     * @param email    login of the person, to find "my" tickets
     */
    public ChatAnswer answer(String question, String email) {
        String text = question.strip();
        if (TICKET_NUMBER.matcher(text).matches()) {
            return aboutTicket(text);
        }
        return Arrays.stream(ChatTopic.values())
                .filter(topic -> withoutMark(topic.getQuestion()).equalsIgnoreCase(withoutMark(text)))
                .findFirst()
                .map(topic -> answer(topic, email))
                .orElseGet(() -> new ChatAnswer(NOT_UNDERSTOOD, List.of(), List.of(), Source.FIXED_TEXT));
    }

    /**
     * Answers one of the example questions.
     *
     * @param topic the button that was pressed
     * @param email login of the person, to find "my" tickets
     */
    public ChatAnswer answer(ChatTopic topic, String email) {
        return switch (topic) {
            case HIGH_URGENCY -> list(finder.highUrgency(), "open ticket is rated high by the AI.",
                    "open tickets are rated high by the AI.", "No open ticket is rated high by the AI.");
            case WITHOUT_PERSON -> list(finder.withoutPerson(), "open ticket has no person yet.",
                    "open tickets have no person yet.", "Every open ticket has a person.");
            case TO_DECIDE -> list(finder.toDecide(), "suggested fix waits for a decision.",
                    "suggested fixes wait for a decision.", "No suggested fix waits for a decision.");
            case MANUAL_REVIEW -> list(finder.manualReview(), "open ticket needs manual review.",
                    "open tickets need manual review.", "No open ticket needs manual review.");
            case MINE -> list(finder.assignedTo(email), "open ticket is assigned to you.",
                    "open tickets are assigned to you.", "No open ticket is assigned to you.");
            case NEW_TODAY -> list(finder.newToday(), "ticket came in today.",
                    "tickets came in today.", "No ticket came in today.");
            case SUMMARY -> summary();
            case CATEGORIES -> categories();
            case DECISIONS -> decisions();
            case HELP -> help();
        };
    }

    /** Writes the sentence above a list, with the right word for one ticket, several or none. */
    private static ChatAnswer list(Found found, String one, String many, String none) {
        String text = found.total() == 0 ? none : found.total() + " " + (found.total() == 1 ? one : many);
        if (found.total() > found.tickets().size()) {
            text += " Here are the " + found.tickets().size() + " oldest.";
        }
        return new ChatAnswer(text, List.of(), found.tickets(), Source.DATABASE);
    }

    /** Shows one ticket and everything that is known about it. */
    private ChatAnswer aboutTicket(String number) {
        Ticket ticket = tickets.findByNumber(number).orElse(null);
        if (ticket == null) {
            return new ChatAnswer("No ticket has the number " + number + ".", List.of(), List.of(), Source.DATABASE);
        }
        List<Fact> facts = new ArrayList<>();
        analyses.of(ticket).ifPresent(analysis -> {
            if (analysis.getState() == AnalysisState.DONE) {
                facts.add(new Fact("Summary", analysis.getSummary()));
                facts.add(new Fact("Error", analysis.getError().isEmpty() ? "None" : analysis.getError()));
            } else if (analysis.getState() == AnalysisState.MANUAL_REVIEW) {
                facts.add(new Fact("Manual review", analysis.getReason()));
            }
        });
        suggestions.of(ticket).filter(suggestion -> suggestion.getState() == SuggestionState.SUGGESTED)
                .ifPresent(suggestion -> addFix(facts, suggestion));
        if (ticket.getSolution() != null) {
            facts.add(new Fact("Solution", ticket.getSolution()));
        }
        String text = facts.isEmpty() ? "Nothing more is known about this ticket yet. Click it to read the email."
                : "This is what I know about " + ticket.getNumber() + ".";
        return new ChatAnswer(text, facts, finder.one(ticket.getId()).tickets(), Source.DATABASE_WITH_AI);
    }

    /** Adds the suggested fix, where it comes from, and what a person decided. */
    private static void addFix(List<Fact> facts, SavedSuggestion suggestion) {
        facts.add(new Fact("Suggested fix", suggestion.getFix()));
        facts.add(new Fact("From old ticket", suggestion.getSourceTicket()));
        Decision decision = suggestion.getDecision();
        facts.add(new Fact("Decision", decision == null ? "Nobody has decided yet"
                : (decision == Decision.APPROVED ? "Approved by " : "Rejected by ")
                        + suggestion.getDecidedBy().getName()));
    }

    /** Shows the same numbers as the dashboard. */
    private ChatAnswer summary() {
        KeyNumbers numbers = dashboard.numbers();
        long resolved = tickets.countByStatus().get(TicketStatus.RESOLVED);
        return numbers("These are all tickets, as on the dashboard.",
                fact("Total", numbers.open() + resolved),
                fact("Open", numbers.open()),
                fact("Resolved", resolved),
                fact("New today", numbers.newToday()),
                fact("High urgency", numbers.highUrgency()),
                fact("Without a person", numbers.withoutPerson()),
                fact("Waiting for a decision", numbers.toDecide()));
    }

    private ChatAnswer categories() {
        return numbers("The AI chose these categories. Tickets that it did not analyze are missing.",
                dashboard.categories().stream()
                        .map(row -> fact(capitalized(row.category().name()), row.tickets()))
                        .toArray(Fact[]::new));
    }

    private ChatAnswer decisions() {
        Decisions decisions = dashboard.decisions();
        return numbers("This is what people decided about the suggested fixes so far.",
                fact("Approved", decisions.approved()),
                fact("Rejected", decisions.rejected()),
                fact("Still open", decisions.open()));
    }

    private static ChatAnswer help() {
        return new ChatAnswer("I can answer the questions on the buttons, and show one ticket.", List.of(
                new Fact("One ticket", "Type its number, such as TKT-1001."),
                new Fact("Manual review", "The AI did not analyze the email, so a person must read it."),
                new Fact("Needs a decision", "The AI suggested a fix, and somebody must approve or reject it."),
                new Fact("Not possible here", "I only read. To change a ticket or decide about a fix, open the ticket.")),
                List.of(), Source.FIXED_TEXT);
    }

    private static ChatAnswer numbers(String text, Fact... facts) {
        return new ChatAnswer(text, List.of(facts), List.of(), Source.DATABASE);
    }

    private static Fact fact(String name, long number) {
        return new Fact(name, Long.toString(number));
    }

    /** Turns {@code OUTAGE} into {@code Outage}. */
    private static String capitalized(String name) {
        return name.charAt(0) + name.substring(1).toLowerCase();
    }

    /** People often leave out the question mark. */
    private static String withoutMark(String question) {
        return question.replaceAll("[?\\s]+$", "");
    }
}
