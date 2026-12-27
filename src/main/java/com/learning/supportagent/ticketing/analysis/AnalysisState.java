package com.learning.supportagent.ticketing.analysis;

/** How far the AI analysis of a ticket is. */
public enum AnalysisState {

    /** The last try failed, and there will be another one. */
    WAITING,

    /** The model gave an answer in the right form. It can still be wrong. */
    DONE,

    /** The AI does not analyze this ticket; a person must read the email. */
    MANUAL_REVIEW
}
