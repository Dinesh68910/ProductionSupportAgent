package com.learning.supportagent.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/**
 * Lets the model analyze support emails. We write only this interface; LangChain4j creates the class
 * behind it at startup, as Spring Data does for a repository.
 *
 * <p>Call it only through {@link EmailAnalyzer}, which checks the email first.
 */
public interface EmailAnalyst {

    /**
     * Describes the problem in an email. The system prompt holds our instructions, and the user
     * prompt holds the email.
     *
     * @param subject subject of the email; replaces {@code {{subject}}} in the user prompt
     * @param body    clean text of the email; replaces {@code {{body}}}
     * @return category, urgency, error and summary. Their form is checked; whether they are right is not
     * @throws dev.langchain4j.service.output.OutputParsingException if the answer does not fit
     *                                                               {@link TicketAnalysis}
     * @throws RuntimeException if Ollama is off or the answer takes too long
     */
    @SystemMessage(fromResource = "/prompts/analyze-email-system.txt")
    @UserMessage(fromResource = "/prompts/analyze-email-user.txt")
    TicketAnalysis analyze(@V("subject") String subject, @V("body") String body);
}
