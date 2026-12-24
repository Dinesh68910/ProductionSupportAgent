package com.learning.supportagent.email;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code inbox} section of {@code application.yml}.
 *
 * @param enabled  whether to connect to the mailbox at all
 * @param protocol {@code imaps} (encrypted), or {@code imap} for the fake server in tests
 * @param host     mail server address
 * @param port     mail server port
 * @param username email address of the test account
 * @param password app password, from an environment variable
 * @param folder   mail folder to read
 * @param pollInterval how often to check for emails
 * @param lookbackDays how many days back to look
 */
@ConfigurationProperties("inbox")
public record InboxProperties(boolean enabled, String protocol, String host, int port,
                              String username, String password, String folder,
                              Duration pollInterval, int lookbackDays) {

    /** Leaves the password out, because a record normally prints every field, also into logs. */
    @Override
    public String toString() {
        return "InboxProperties[%s://%s:%d/%s, username=%s, password=hidden]"
                .formatted(protocol, host, port, folder, username);
    }
}
