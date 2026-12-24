package com.learning.supportagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Starting point of the production support agent.
 *
 * <p>Spring looks for components in this package and the packages below it, so all our code
 * (email, ticketing, knowledge, agent, rules) must live under {@code com.learning.supportagent}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan // finds AgentProperties and fills it from application.yml
public class SupportAgentApplication {

    /**
     * Starts Spring and the embedded web server, then keeps running until stopped.
     *
     * @param args command-line options, for example {@code --server.port=8081}
     */
    public static void main(String[] args) {
        SpringApplication.run(SupportAgentApplication.class, args);
    }
}
