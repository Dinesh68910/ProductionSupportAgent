package com.learning.supportagent.ticketing.suggestion;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/**
 * An experiment, not used by the app: an AI Service with a tool. The model decides itself whether, how
 * often and with which words it searches.
 */
interface FixAgent {

    /** A small model can ask for the tool again and again. After this many rounds, LangChain4j stops it. */
    int MAX_ROUNDS = 3;

    /**
     * Lets the model work on a problem until it writes an answer.
     *
     * @param problem text of the new ticket
     * @return the answer as plain text, together with the tool calls that the model asked for
     * @throws RuntimeException if the model does not answer, or asks for the tool too often
     */
    @SystemMessage(fromResource = "/prompts/fix-agent-system.txt")
    @UserMessage("<new-problem>\n{{it}}\n</new-problem>\n\nSearch for old solved tickets first.")
    Result<String> suggest(String problem);

    /** Lets LangChain4j write the class behind this interface, and gives the model the tool. */
    static FixAgent create(ChatModel model, TicketSearchTool tool) {
        return AiServices.builder(FixAgent.class)
                .chatModel(model)
                .tools(tool)
                .maxToolCallingRoundTrips(MAX_ROUNDS)
                .build();
    }
}
