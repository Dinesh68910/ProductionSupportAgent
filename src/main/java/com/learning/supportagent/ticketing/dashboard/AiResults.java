package com.learning.supportagent.ticketing.dashboard;

/**
 * What the AI did with the tickets that it has finished. Tickets that still wait are not included.
 *
 * @param fixSuggested the AI suggested a fix, whatever a person decided later
 * @param givenToTeam  there was no fix to suggest, or the AI failed, so a team got the ticket
 * @param manualReview the AI did not analyze the email, so a person must read it
 */
public record AiResults(long fixSuggested, long givenToTeam, long manualReview) {

    public long total() {
        return fixSuggested + givenToTeam + manualReview;
    }

    /** Returns the share of one of the numbers in percent, rounded. */
    public long percent(long number) {
        return total() == 0 ? 0 : Math.round(100.0 * number / total());
    }

    /**
     * Returns the diameter of a circle, from 0 to 100. The root makes the <em>area</em> fit the number:
     * with the diameter itself, a number twice as large would look four times as large.
     */
    public long circle(long number) {
        long largest = Math.max(fixSuggested, Math.max(givenToTeam, manualReview));
        return largest == 0 ? 0 : Math.round(100 * Math.sqrt((double) number / largest));
    }
}
