package com.learning.supportagent.email;

/**
 * One received email, with only the parts the agent needs.
 *
 * @param messageId unique ID of the email, see {@link InboxReader#idOf}
 * @param sender    email address of the sender
 * @param subject   subject line; empty if there is none
 * @param body      clean text of the email, without HTML
 */
public record IncomingEmail(String messageId, String sender, String subject, String body) {
}
