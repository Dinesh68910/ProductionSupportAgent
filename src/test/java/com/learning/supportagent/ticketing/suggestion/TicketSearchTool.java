package com.learning.supportagent.ticketing.suggestion;

import com.learning.supportagent.knowledge.SimilarTicket;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.util.List;

/**
 * Our search as a tool for the model. LangChain4j sends the name and the descriptions to the model. The
 * model cannot run it: it only asks for it, and LangChain4j then calls this method.
 */
class TicketSearchTool {

    static final String NOTHING_FOUND = "Nothing was found. Answer only: No similar ticket.";

    private final FixSuggester suggester;

    TicketSearchTool(FixSuggester suggester) {
        this.suggester = suggester;
    }

    /**
     * Finds the same old tickets as the workflow, if the model sends the same text.
     *
     * @param problem what the model wants to search for; it writes this text itself
     * @return the old tickets as text for the model
     */
    @Tool("Finds old solved tickets about a similar problem, with their solutions")
    String searchSolvedTickets(@P("the problem in the words of the email") String problem) {
        List<SimilarTicket> oldTickets = suggester.findOldTickets(problem);
        return oldTickets.isEmpty() ? NOTHING_FOUND : FixSuggester.describe(oldTickets);
    }
}
