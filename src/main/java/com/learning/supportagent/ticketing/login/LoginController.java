package com.learning.supportagent.ticketing.login;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Shows the login page and leads to the first page after the login. */
@Controller
public class LoginController {

    /** Shows the form. Spring Security itself handles the submitted form (POST /login). */
    @GetMapping("/login")
    String login() {
        return "login";
    }

    /** Sends the start address, where people land after the login, on to the ticket list. */
    @GetMapping("/")
    String home() {
        return "redirect:/tickets";
    }
}
