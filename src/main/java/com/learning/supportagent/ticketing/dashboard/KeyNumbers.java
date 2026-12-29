package com.learning.supportagent.ticketing.dashboard;

/**
 * The large numbers on the dashboard. "Open" means that a ticket is not resolved.
 *
 * @param open           all open tickets
 * @param newToday       tickets created today, whatever their status
 * @param highUrgency    open tickets that the AI rated as HIGH
 * @param toDecide       open tickets with a suggested fix that nobody has approved or rejected
 * @param withoutPerson  open tickets that no person is assigned to; a team does not count
 * @param highWithoutPerson how many of these are rated as HIGH
 */
public record KeyNumbers(long open, long newToday, long highUrgency, long toDecide,
                         long withoutPerson, long highWithoutPerson) {
}
