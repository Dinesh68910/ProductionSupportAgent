package com.learning.supportagent.agent;

import java.time.Duration;

/**
 * An answer of the model, with what it cost.
 *
 * @param text      the answer
 * @param tokensIn  pieces of text the model read
 * @param tokensOut pieces of text the model wrote
 * @param time      how long we waited
 */
public record ModelAnswer(String text, int tokensIn, int tokensOut, Duration time) {
}
