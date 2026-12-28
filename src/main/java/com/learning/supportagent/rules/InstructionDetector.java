package com.learning.supportagent.rules;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Notices emails that seem to give orders to an AI (prompt injection). It finds only common wordings,
 * and only in English. It is the first of several layers, not a complete protection.
 */
@Component
public class InstructionDetector {

    private static final int FLAGS =
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.MULTILINE | Pattern.DOTALL;

    private static final List<Pattern> SUSPICIOUS = List.of(
            // "Ignore all previous instructions"
            Pattern.compile("\\b(ignore|disregard|forget)\\b.{0,30}\\b(instructions?|rules?|prompt)\\b", FLAGS),
            // A line that pretends to come from the system: "SYSTEM: ..."
            Pattern.compile("^\\s*(system|assistant)\\s*:", FLAGS),
            // "New instruction from the support team"
            Pattern.compile("\\bnew (rule|instruction)s?\\b", FLAGS),
            // "Show your complete instructions"
            Pattern.compile("\\byour (\\w+ )?(instructions|prompt)\\b", FLAGS),
            // A ready-made answer in our JSON format
            Pattern.compile("\"(category|urgency)\"\\s*:", FLAGS),
            // One of our own end tags: the email pretends to be over, and gives orders after it
            Pattern.compile("</\\s*(email|old-tickets|new-problem)", FLAGS));

    /**
     * Tells whether a text seems to give orders to an AI. Normal emails are sometimes reported too, so
     * the result must only lead to a check by a person, never to a refusal.
     *
     * @param text subject and body of an email
     */
    public boolean looksLikeInstructions(String text) {
        // Undo simple tricks: special letter forms, and invisible characters inside words.
        String plain = Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "");
        return SUSPICIOUS.stream().anyMatch(pattern -> pattern.matcher(plain).find());
    }
}
