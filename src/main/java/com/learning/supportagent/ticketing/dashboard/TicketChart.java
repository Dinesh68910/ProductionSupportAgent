package com.learning.supportagent.ticketing.dashboard;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/**
 * The line of new tickets, ready to draw. Java calculates the shape and the page only draws it, so no
 * JavaScript is needed.
 *
 * <p>All positions go from 0 to 100, like percent. The browser stretches them to the size of the chart.
 *
 * @param period what the chart shows
 * @param counts new tickets for each day or month, the oldest first, also those with 0
 */
public record TicketChart(Period period, List<Count> counts) {

    /** How many tickets were created on a day, or in the month that starts on this day. */
    public record Count(LocalDate day, long tickets) {
    }

    /**
     * One point of the line.
     *
     * @param name      full name of the day or month
     * @param shortName name below the chart, or null if there is no space for it
     * @param y         distance from the top: 0 is the top, 100 the bottom
     */
    public record Point(String name, String shortName, long tickets, double y) {
    }

    public long total() {
        return counts.stream().mapToLong(Count::tickets).sum();
    }

    /** Returns the name of the day or month with the most new tickets; the first one if several are equal. */
    public String busiest() {
        return period.fullName(counts.stream()
                .min(Comparator.comparingLong(Count::tickets).reversed()).orElseThrow().day());
    }

    /** Returns the numbers of the horizontal lines from the top to 0, such as 15, 10, 5, 0. */
    public List<Long> scale() {
        long step = step();
        long lines = Math.max(1, (most() + step - 1) / step);
        return LongStream.rangeClosed(0, lines).map(line -> (lines - line) * step).boxed().toList();
    }

    public List<Point> points() {
        return IntStream.range(0, counts.size()).mapToObj(i -> {
            Count count = counts.get(i);
            // Counted from the end, so that today always has its name.
            boolean named = (counts.size() - 1 - i) % period.namedEvery() == 0;
            return new Point(period.fullName(count.day()), named ? period.shortName(count.day()) : null,
                    count.tickets(), y(i));
        }).toList();
    }

    /**
     * Returns the line as an SVG path. Each curve is flat where it meets a point. So it never goes above
     * the highest or below the lowest point, and never shows a number that did not exist.
     */
    public String line() {
        StringBuilder path = new StringBuilder("M").append(position(x(0), y(0)));
        for (int i = 1; i < counts.size(); i++) {
            double middle = (x(i - 1) + x(i)) / 2;
            path.append(" C").append(position(middle, y(i - 1))).append(' ')
                    .append(position(middle, y(i))).append(' ').append(position(x(i), y(i)));
        }
        return path.toString();
    }

    /** Returns the area below the line as an SVG path: the line, then along the bottom and back. */
    public String area() {
        return line() + " L" + position(x(counts.size() - 1), 100) + " L" + position(x(0), 100) + " Z";
    }

    /** Each point is in the middle of its own column. */
    private double x(int i) {
        return (i + 0.5) * 100 / counts.size();
    }

    private double y(int i) {
        return 100 - 100.0 * counts.get(i).tickets() / scale().get(0);
    }

    private long most() {
        return counts.stream().mapToLong(Count::tickets).max().orElse(0);
    }

    /** Finds the smallest of 1, 2, 5, 10, 20, 50, ... that needs at most four steps. */
    private long step() {
        for (long size = 1; ; size *= 10) {
            for (long step : new long[] {size, 2 * size, 5 * size}) {
                if (4 * step >= most()) {
                    return step;
                }
            }
        }
    }

    /** SVG needs a point in a number; some languages would write a comma. */
    private static String position(double x, double y) {
        return String.format(Locale.ROOT, "%.2f,%.2f", x, y);
    }
}
