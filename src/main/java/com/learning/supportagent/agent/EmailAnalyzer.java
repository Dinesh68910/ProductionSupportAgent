package com.learning.supportagent.agent;

import com.learning.supportagent.rules.InstructionDetector;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * The only way for an email to reach the model. It protects the call to {@link EmailAnalyst}, so other
 * classes must use this one.
 */
@Component
public class EmailAnalyzer {

    /** About 1500 tokens in English. Model input is limited to 4096 tokens, including our prompt. */
    static final int MAX_BODY_LENGTH = 6000;

    private final InstructionDetector detector;
    private final EmailAnalyst analyst;

    public EmailAnalyzer(InstructionDetector detector, EmailAnalyst analyst) {
        this.detector = detector;
        this.analyst = analyst;
    }

    /**
     * Analyzes an email, unless it looks harmful.
     *
     * @param subject subject of the email
     * @param body    clean text of the email; only the first {@value #MAX_BODY_LENGTH} characters are used
     * @return the analysis, or empty if the email seems to give orders to the AI. It was then not sent
     *         to the model, and a person should read it
     * @throws RuntimeException if the model does not answer, or its answer does not fit
     */
    public Optional<TicketAnalysis> analyze(String subject, String body) {
        if (detector.looksLikeInstructions(subject + "\n" + body)) {
            return Optional.empty();
        }
        String shortBody = body.length() > MAX_BODY_LENGTH ? body.substring(0, MAX_BODY_LENGTH) : body;
        return Optional.of(analyst.analyze(subject, shortBody));
    }
}
