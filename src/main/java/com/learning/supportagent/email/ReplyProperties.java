package com.learning.supportagent.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code reply} settings from application.yml.
 *
 * @param enabled    false = never send a reply
 * @param maxPerHour most replies to one person in an hour; stops loops that no other rule catches
 * @param senderName name shown as the sender, and at the end of the email
 */
@ConfigurationProperties("reply")
public record ReplyProperties(boolean enabled, int maxPerHour, String senderName) {
}
