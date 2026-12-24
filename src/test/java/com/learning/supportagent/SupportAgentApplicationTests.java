package com.learning.supportagent;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Checks that the application can start. */
@SpringBootTest(properties = {
        "inbox.enabled=false", // tests must not connect to the real mailbox
        "MAIL_USERNAME=test@example.com",
        "MAIL_PASSWORD=not-a-real-password",
        "DB_PASSWORD=not-a-real-password"
})
@Import(TestDatabase.class)
class SupportAgentApplicationTests {

    /**
     * Has no code on purpose: {@code @SpringBootTest} starts Spring first, so the test fails
     * if any component or setting is broken.
     */
    @Test
    void contextLoads() {
    }
}
