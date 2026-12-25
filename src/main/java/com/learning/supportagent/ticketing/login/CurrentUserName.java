package com.learning.supportagent.ticketing.login;

import java.security.Principal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Gives every page the name of the logged-in user, so no controller has to do it. */
@ControllerAdvice
public class CurrentUserName {

    private final AppUserRepository users;

    public CurrentUserName(AppUserRepository users) {
        this.users = users;
    }

    /**
     * Runs before each controller method; pages use the result as {@code ${userName}}.
     *
     * @param principal the logged-in user, whose name is the email address; null on the login page
     * @return the name, the email address if the user was deleted, or null without a login
     */
    @ModelAttribute("userName")
    String userName(Principal principal) {
        if (principal == null) {
            return null;
        }
        return users.findByEmailIgnoreCase(principal.getName())
                .map(AppUser::getName).orElse(principal.getName());
    }
}
