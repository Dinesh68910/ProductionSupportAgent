package com.learning.supportagent.chat;

import com.learning.supportagent.chat.ChatHistory.Exchange;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** Shows the chat and takes the questions. */
@Controller
public class ChatController {

    static final int MAX_QUESTION_LENGTH = 500;

    private final ChatService chat;
    private final ChatHistory history;

    /**
     * @param history looks like one object, but Spring forwards each call to the object of the person who
     *                sent the request
     */
    public ChatController(ChatService chat, ChatHistory history) {
        this.chat = chat;
        this.history = history;
    }

    /** Shows the page with the conversation so far. */
    @GetMapping("/chat")
    String show(Model model) {
        model.addAttribute("exchanges", history.all());
        model.addAttribute("topics", ChatTopic.values());
        model.addAttribute("maxLength", MAX_QUESTION_LENGTH);
        return "chat";
    }

    /** Answers a question when the browser runs no JavaScript: the whole page is loaded again. */
    @PostMapping("/chat")
    String ask(@RequestParam(required = false) ChatTopic topic, @RequestParam(defaultValue = "") String question,
               Principal login) {
        answer(topic, question, login);
        return "redirect:/chat#latest"; // F5 then does not ask again
    }

    /**
     * Answers a question that {@code chat.js} sent. The header tells the two apart.
     *
     * @return only the HTML of the new question and answer, which {@code chat.js} puts into the page
     */
    @PostMapping(value = "/chat", headers = "X-Requested-With=fetch")
    String askWithoutReload(@RequestParam(required = false) ChatTopic topic,
                            @RequestParam(defaultValue = "") String question, Principal login, Model model) {
        model.addAttribute("exchanges", List.of(answer(topic, question, login)));
        return "chat :: exchange";
    }

    /** Empties the conversation. No ticket is changed. */
    @PostMapping("/chat/new")
    String startAgain() {
        history.clear();
        return "redirect:/chat";
    }

    /** Answers the button if one was pressed, otherwise the typed text, and remembers both. */
    private Exchange answer(ChatTopic topic, String question, Principal login) {
        if (topic != null) {
            return history.add(topic.getQuestion(), chat.answer(topic, login.getName()));
        }
        if (question.isBlank() || question.length() > MAX_QUESTION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST); // the page does not allow it either
        }
        return history.add(question.strip(), chat.answer(question, login.getName()));
    }
}
