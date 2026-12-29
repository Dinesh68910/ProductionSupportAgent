package com.learning.supportagent.ticketing.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Checks the calculations of the drawings, without Spring or a database. */
class TicketChartTests {

    /** The scale has at most four steps and round numbers. */
    @ParameterizedTest
    @CsvSource({"0, '1,0'", "1, '1,0'", "4, '4,3,2,1,0'", "5, '6,4,2,0'", "11, '15,10,5,0'", "40, '40,30,20,10,0'",
            "41, '60,40,20,0'"})
    void choosesScale(long most, String scale) {
        assertThat(chart(0, most).scale()).map(String::valueOf).containsExactly(scale.split(","));
    }

    @Test
    void drawsLine() {
        assertThat(chart(0, 4).line()).isEqualTo("M25.00,100.00 C50.00,100.00 50.00,0.00 75.00,0.00");
        assertThat(chart(0, 4).area()).endsWith(" 75.00,0.00 L75.00,100.00 L25.00,100.00 Z");
    }

    /** Names are counted from the last day, so today always has one. */
    @Test
    void namesDays() {
        List<TicketChart.Point> points = chart(1, 0, 3, 0, 0, 0, 0, 3).points();

        assertThat(points).extracting(TicketChart.Point::shortName)
                .containsExactly("21 Dec", null, null, null, null, null, null, "28 Dec");
        assertThat(points.get(7).name()).isEqualTo("Mon 28 Dec");
        assertThat(chart(1, 0, 3, 0, 0, 0, 0, 3).busiest()).isEqualTo("Wed 23 Dec");
    }

    /** A quarter of the tickets gets half the diameter, which is a quarter of the area. */
    @Test
    void sizesCircles() {
        AiResults results = new AiResults(8, 2, 0);

        assertThat(results.circle(8)).isEqualTo(100);
        assertThat(results.circle(2)).isEqualTo(50);
        assertThat(results.circle(0)).isZero();
        assertThat(results.percent(2)).isEqualTo(20);
        assertThat(new AiResults(0, 0, 0).percent(0)).isZero();
    }

    /** Makes a chart of days that ends on 28 December 2026. */
    private static TicketChart chart(long... tickets) {
        LocalDate last = LocalDate.of(2026, 12, 28);
        return new TicketChart(Period.DAYS_30, IntStream.range(0, tickets.length)
                .mapToObj(i -> new TicketChart.Count(last.minusDays(tickets.length - 1 - i), tickets[i])).toList());
    }
}
