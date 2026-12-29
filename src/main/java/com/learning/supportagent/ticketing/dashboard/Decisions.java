package com.learning.supportagent.ticketing.dashboard;

/**
 * What people decided about the suggested fixes.
 *
 * @param open suggestions of open tickets that nobody has decided about, as in {@link KeyNumbers#toDecide}
 */
public record Decisions(long approved, long rejected, long open) {

    public long decided() {
        return approved + rejected;
    }
}
