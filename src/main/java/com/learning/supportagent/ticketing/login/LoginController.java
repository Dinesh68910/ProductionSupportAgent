package com.learning.supportagent.ticketing.login;

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Shows the login page and the first page after the login. */
@Controller
public class LoginController {

    private final AppUserRepository users;

    public LoginController(AppUserRepository users) {
        this.users = users;
    }

    /** Shows the form. Spring Security itself handles the submitted form (POST /login). */
    @GetMapping("/login")
    String login() {
        return "login";
    }

    /**
     * Shows who is logged in. Step 6.2 replaces this page with the ticket list.
     *
     * @param principal the logged-in user; its name is the email address
     */
    @GetMapping("/")
    String home(Principal principal, Model model) {
        model.addAttribute("name", users.findByEmailIgnoreCase(principal.getName())
                .map(AppUser::getName).orElse(principal.getName()));
        return "home";
    }
}
