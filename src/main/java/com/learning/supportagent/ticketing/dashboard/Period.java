package com.learning.supportagent.ticketing.dashboard;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The time that the chart shows. The page sends the name: {@code /dashboard?period=DAYS_7}. */
public enum Period {

    DAYS_7("7 days", "1 day", 1, "EEE", "EEE d MMM"),

    DAYS_30("30 days", "1 day", 7, "d MMM", "EEE d MMM"),

    MONTHS_12("12 months", "1 month", 2, "MMM", "MMMM yyyy");

    private final String label;

    private final String step;

    private final int namedEvery;

    private final DateTimeFormatter shortName;

    private final DateTimeFormatter fullName;

    Period(String label, String step, int namedEvery, String shortName, String fullName) {
        this.label = label;
        this.step = step;
        this.namedEvery = namedEvery;
        this.shortName = DateTimeFormatter.ofPattern(shortName, Locale.ENGLISH);
        this.fullName = DateTimeFormatter.ofPattern(fullName, Locale.ENGLISH);
    }

    /** Returns the first day of the period. The last point is always today or this month. */
    LocalDate firstDay(LocalDate today) {
        return switch (this) {
            case DAYS_7 -> today.minusDays(6);
            case DAYS_30 -> today.minusDays(29);
            case MONTHS_12 -> today.withDayOfMonth(1).minusMonths(11);
        };
    }

    /** The distance between two points, as PostgreSQL writes it. */
    String step() {
        return step;
    }

    /** Every how many points a name is written below the chart. More names would not fit on a phone. */
    int namedEvery() {
        return namedEvery;
    }

    /** The name below the chart, such as {@code 28 Dec}. */
    String shortName(LocalDate day) {
        return shortName.format(day);
    }

    /** The name in the text of the mouse, such as {@code Mon 28 Dec}. */
    String fullName(LocalDate day) {
        return fullName.format(day);
    }

    /** Returns the text on the button. */
    public String getLabel() {
        return label;
    }
}
