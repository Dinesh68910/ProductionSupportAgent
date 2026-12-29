package com.learning.supportagent.chat;

/** The questions that the chat can answer. Each one is an example button on the page. */
public enum ChatTopic {

    HIGH_URGENCY("High urgency", "Which open tickets are high urgency?"),
    WITHOUT_PERSON("Needs assignment", "Which open tickets have no person?"),
    TO_DECIDE("Needs a decision", "Which suggested fixes wait for a decision?"),
    MANUAL_REVIEW("Manual review", "Which open tickets need manual review?"),
    MINE("My tickets", "Which open tickets are assigned to me?"),
    NEW_TODAY("New today", "Which tickets came in today?"),
    SUMMARY("Summary", "How many tickets are there?"),
    CATEGORIES("Categories", "How many tickets does each category have?"),
    DECISIONS("Approved fixes", "How many fixes were approved or rejected?"),
    HELP("Help", "What can I ask?");

    private final String shortName;
    private final String question;

    ChatTopic(String shortName, String question) {
        this.shortName = shortName;
        this.question = question;
    }

    /** Returns the text of the small button below a conversation. */
    public String getShortName() {
        return shortName;
    }

    /** Returns the complete question, as it stands in the conversation. */
    public String getQuestion() {
        return question;
    }
}
