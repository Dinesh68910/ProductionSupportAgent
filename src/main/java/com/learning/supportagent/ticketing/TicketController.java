package com.learning.supportagent.ticketing;

import com.learning.supportagent.agent.AgentProperties;
import com.learning.supportagent.ticketing.analysis.AnalysisService;
import com.learning.supportagent.ticketing.login.AppUser;
import com.learning.supportagent.ticketing.login.AppUserRepository;
import com.learning.supportagent.ticketing.suggestion.Decision;
import com.learning.supportagent.ticketing.suggestion.SavedSuggestion;
import com.learning.supportagent.ticketing.suggestion.SuggestionService;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** Shows the ticket pages. */
@Controller
public class TicketController {

    private final TicketService service;

    private final AppUserRepository users;

    private final AnalysisService analyses;

    private final SuggestionService suggestions;

    private final double minScore;

    public TicketController(TicketService service, AppUserRepository users, AnalysisService analyses,
                            SuggestionService suggestions, AgentProperties properties) {
        this.service = service;
        this.users = users;
        this.analyses = analyses;
        this.suggestions = suggestions;
        this.minScore = properties.search().minScore();
    }

    /**
     * Shows the ticket list, and above it how many tickets have which status. A number search looks at
     * all tickets, whatever their status.
     *
     * @param status show only this status; all tickets if it is missing
     * @param number search text such as {@code TKT-1001} or {@code 1001}; no search if it is blank
     * @param page   page of the list; the first one is 0
     */
    @GetMapping("/tickets")
    String list(@RequestParam(required = false) TicketStatus status,
                @RequestParam(defaultValue = "") String number,
                @RequestParam(defaultValue = "0") int page,
                Model model) {
        boolean searching = !number.isBlank();
        Page<Ticket> tickets = searching
                ? new PageImpl<>(service.findByNumber(number).map(List::of).orElse(List.of()))
                : service.list(status, page);
        Map<TicketStatus, Long> counts = service.countByStatus();
        model.addAttribute("tickets", tickets);
        model.addAttribute("counts", counts);
        model.addAttribute("total", counts.values().stream().mapToLong(Long::longValue).sum());
        model.addAttribute("analyses", analyses.ofAll(tickets.getContent()));
        model.addAttribute("suggestions", suggestions.ofAll(tickets.getContent()));
        model.addAttribute("statuses", TicketStatus.values());
        model.addAttribute("status", searching ? null : status);
        model.addAttribute("number", number.strip());
        return "tickets";
    }

    /** Shows one ticket with its emails, what the AI found out, and the form to work on it. */
    @GetMapping("/tickets/{id}")
    String details(@PathVariable long id, Model model) {
        Ticket ticket = existing(id);
        return detailsPage(ticket, formWithDraft(ticket), null, model);
    }

    /** Fills the form. If the ticket has no solution yet, the approved fix is a draft. It is not saved. */
    private TicketForm formWithDraft(Ticket ticket) {
        TicketForm form = TicketForm.of(ticket);
        String solution = form.solution() != null ? form.solution()
                : suggestions.approvedFix(ticket).orElse(null);
        return new TicketForm(form.version(), form.status(), form.assigneeId(), solution);
    }

    /**
     * Saves the form. If that is not possible, the page comes back with the reason and with
     * everything the admin typed.
     */
    @PostMapping("/tickets/{id}")
    String save(@PathVariable long id, TicketForm form, Model model) {
        Ticket ticket = existing(id);
        String error;
        try {
            if (form.status() == TicketStatus.RESOLVED && suggestions.isOnlyTheFix(ticket, form.solution())) {
                throw new TicketChangeRefusedException("Not saved: the solution is still the text of the AI. "
                        + "Write what was really wrong and what you did.");
            }
            service.update(id, form);
            return "redirect:/tickets/" + id + "?saved"; // F5 then does not send the form again
        } catch (TicketChangeRefusedException e) {
            error = e.getMessage();
        } catch (OptimisticLockingFailureException e) {
            error = "Not saved: somebody else changed this ticket. "
                    + "Copy your text, then open the ticket again.";
        }
        return detailsPage(existing(id), form, error, model);
    }

    /**
     * Saves the decision about the suggested fix.
     *
     * @param decision which button was pressed: {@code APPROVED} or {@code REJECTED}
     * @param login    the person who is logged in. It comes from the session, not from the form, so nobody
     *                 can decide in the name of somebody else
     */
    @PostMapping("/tickets/{id}/decision")
    String decide(@PathVariable long id, @RequestParam Decision decision, Principal login, Model model) {
        Ticket ticket = existing(id);
        try {
            AppUser person = users.findByEmailIgnoreCase(login.getName()).orElseThrow(
                    () -> new TicketChangeRefusedException("Your login does not exist any more."));
            suggestions.decide(ticket, decision, person);
            return "redirect:/tickets/" + id + "?saved";
        } catch (TicketChangeRefusedException e) {
            return detailsPage(ticket, TicketForm.of(ticket), e.getMessage(), model);
        }
    }

    /** Finds the ticket, or answers "404 not found". */
    private Ticket existing(long id) {
        return service.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private String detailsPage(Ticket ticket, TicketForm form, String error, Model model) {
        model.addAttribute("ticket", ticket);
        model.addAttribute("messages", service.followUpsOf(ticket));
        model.addAttribute("analysis", analyses.of(ticket).orElse(null));
        SavedSuggestion suggestion = suggestions.of(ticket).orElse(null);
        model.addAttribute("suggestion", suggestion);
        // The original solution is shown next to the fix, because the AI can change its meaning.
        model.addAttribute("source", suggestion == null || suggestion.getSourceTicket() == null
                ? null : service.findByNumber(suggestion.getSourceTicket()).orElse(null));
        model.addAttribute("minScore", minScore);
        model.addAttribute("form", form);
        model.addAttribute("error", error);
        model.addAttribute("statuses", TicketStatus.values());
        model.addAttribute("users", users.findAll(Sort.by("name")));
        return "ticket";
    }
}
