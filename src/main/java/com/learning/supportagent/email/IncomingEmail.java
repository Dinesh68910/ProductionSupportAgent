package com.learning.supportagent.email;

import java.util.List;

/**
 * One received email, with only the parts the agent needs.
 *
 * @param messageId  unique ID of the email, see {@link InboxReader#idOf}
 * @param sender     email address of the sender
 * @param subject    subject line; empty if there is none
 * @param body       clean text of the email, without HTML
 * @param automatic  true if a program sent it, such as an out-of-office message
 * @param references IDs of the earlier emails in the same conversation, oldest first; often empty
 */
public record IncomingEmail(String messageId, String sender, String subject, String body,
                            boolean automatic, List<String> references) {
}
