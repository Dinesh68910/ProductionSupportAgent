package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.learning.supportagent.agent.AgentProperties;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.model.embedding.EmbeddingModel;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests the real LangChain4j connection against a small web server that plays Ollama. */
class EmbeddingModelConfigTests {

    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> request = new AtomicReference<>();
    private int status = 200;
    private HttpServer fakeOllama;

    @BeforeEach
    void start() throws IOException {
        fakeOllama = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        fakeOllama.createContext("/api/embed", exchange -> {
            calls.incrementAndGet();
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] reply = "{\"model\":\"test-embedding\",\"embeddings\":[[0.6,0.8]]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });
        fakeOllama.start();
    }

    @AfterEach
    void stop() {
        fakeOllama.stop(0);
    }

    @Test
    void sendsTextAndReceivesNumbers() {
        assertThat(connect().embed("Error 502").content().vector()).containsExactly(0.6f, 0.8f);
        assertThat(request.get()).contains("test-embedding", "Error 502").doesNotContain("test-chat");
    }

    @Test
    void triesOnlyOnce() {
        status = 500;

        assertThatThrownBy(() -> connect().embed("Error 502")).isInstanceOf(RuntimeException.class);
        assertThat(calls).hasValue(1);
    }

    private EmbeddingModel connect() {
        String address = "http://localhost:" + fakeOllama.getAddress().getPort();
        return new EmbeddingModelConfig().embeddingModel(new AgentProperties(
                new AgentProperties.Ai(address, "test-chat", "test-embedding", 0, Duration.ofSeconds(10)),
                null, null));
    }
}
