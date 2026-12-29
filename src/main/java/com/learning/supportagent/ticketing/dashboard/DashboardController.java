package com.learning.supportagent.ticketing.dashboard;

import com.learning.supportagent.ticketing.TicketService;
import com.learning.supportagent.ticketing.TicketStatus;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Shows the dashboard, the first page after the login. */
@Controller
public class DashboardController {

    private final DashboardService dashboard;

    private final TicketService tickets;

    public DashboardController(DashboardService dashboard, TicketService tickets) {
        this.dashboard = dashboard;
        this.tickets = tickets;
    }

    /**
     * Shows the numbers of all tickets, what the AI did, and the tickets that need a person.
     *
     * @param period the time of the chart; the other widgets always count all tickets
     */
    @GetMapping("/dashboard")
    String show(@RequestParam(defaultValue = "DAYS_30") Period period, Model model) {
        Map<TicketStatus, Long> counts = tickets.countByStatus();
        model.addAttribute("counts", counts);
        model.addAttribute("total", counts.values().stream().mapToLong(Long::longValue).sum());
        model.addAttribute("statuses", TicketStatus.values());
        model.addAttribute("numbers", dashboard.numbers());
        model.addAttribute("attention", dashboard.needsAttention());
        model.addAttribute("periods", Period.values());
        model.addAttribute("chart", dashboard.ticketsPerPeriod(period));
        model.addAttribute("ai", dashboard.aiResults());
        model.addAttribute("decisions", dashboard.decisions());
        model.addAttribute("categories", dashboard.categories());
        return "dashboard";
    }
}
