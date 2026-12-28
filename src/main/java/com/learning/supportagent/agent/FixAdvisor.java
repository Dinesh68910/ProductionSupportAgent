package com.learning.supportagent.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/**
 * Lets the model suggest a fix from old solved tickets. LangChain4j creates the class behind it, as for
 * {@link EmailAnalyst}. Call it only through {@code FixSuggester}, which prepares the texts.
 */
public interface FixAdvisor {

    /**
     * Chooses the old ticket with the same problem, and turns its solution into a suggestion. It always
     * chooses one, so do not ask when no old ticket is similar.
     *
     * @param tickets the old tickets with their solutions; replaces {@code {{tickets}}} in the user prompt
     * @param problem text of the new ticket; replaces {@code {{problem}}}
     * @return the suggestion. Only its form is checked here, not whether it is right
     * @throws RuntimeException if the model does not answer, or its answer does not fit
     */
    @SystemMessage(fromResource = "/prompts/suggest-fix-system.txt")
    @UserMessage(fromResource = "/prompts/suggest-fix-user.txt")
    SuggestedFix suggest(@V("tickets") String tickets, @V("problem") String problem);
}
