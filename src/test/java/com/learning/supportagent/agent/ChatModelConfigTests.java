package com.learning.supportagent.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.exception.TimeoutException;
import dev.langchain4j.model.chat.ChatModel;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests the real LangChain4j connection against a small web server that plays Ollama. */
class ChatModelConfigTests {

    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> request = new AtomicReference<>();
    private HttpServer fakeOllama;

    @BeforeEach
    void start() throws IOException {
        fakeOllama = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        fakeOllama.start();
    }

    @AfterEach
    void stop() {
        fakeOllama.stop(0);
    }

    /** Our settings are sent to Ollama, and its JSON becomes our answer. */
    @Test
    void sendsOurSettings() {
        answerWith("Hello");

        ModelAnswer answer = new HelloModel(connect(Duration.ofSeconds(10))).ask("Hi");

        assertThat(answer.text()).isEqualTo("Hello");
        assertThat(answer.tokensIn()).isEqualTo(5);
        assertThat(request.get().replaceAll("\\s", ""))
                .contains("\"model\":\"test-model\"", "\"temperature\":0.0", "\"num_predict\":300", "\"content\":\"Hi\"");
    }

    /** Ollama receives the fields of our record and the allowed values. */
    @Test
    void sendsFieldsOfTheRecord() {
        answerWith("{\\\"category\\\":\\\"DATA\\\",\\\"urgency\\\":\\\"LOW\\\",\\\"error\\\":\\\"none\\\",\\\"summary\\\":\\\"Empty\\\"}");

        TicketAnalysis analysis = new ChatModelConfig().emailAnalyst(connect(Duration.ofSeconds(10)))
                .analyze("Report", "It is empty");

        assertThat(analysis).isEqualTo(new TicketAnalysis(Category.DATA, Urgency.LOW, "", "Empty"));
        assertThat(request.get().replaceAll("\\s", "")).contains("\"format\":{",
                "\"enum\":[\"OUTAGE\",\"ACCESS\",\"DATA\",\"BUG\",\"QUESTION\",\"OTHER\"]",
                "\"enum\":[\"LOW\",\"MEDIUM\",\"HIGH\"]",
                "\"required\":[\"category\",\"urgency\",\"error\",\"summary\"]");
    }

    /** A model that never answers is given up after the time limit, and is not asked again. */
    @Test
    void stopsWaitingAfterTimeout() {
        CountDownLatch testIsOver = new CountDownLatch(1);
        fakeOllama.createContext("/api/chat", exchange -> {
            calls.incrementAndGet();
            try {
                testIsOver.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        try {
            assertThatThrownBy(() -> connect(Duration.ofMillis(500)).chat("Hi"))
                    .isInstanceOf(TimeoutException.class);
            assertThat(calls).hasValue(1);
        } finally {
            testIsOver.countDown();
        }
    }

    /** Creating the connection works without Ollama; only a question fails. */
    @Test
    void failsOnlyWhenAskedIfOllamaIsOff() {
        ChatModel model = connect(Duration.ofSeconds(5));
        fakeOllama.stop(0);

        assertThatThrownBy(() -> model.chat("Hi")).hasRootCauseInstanceOf(IOException.class);
    }

    /** Lets the fake Ollama keep each request and give this answer. */
    private void answerWith(String content) {
        byte[] reply = """
                {"model":"test-model","message":{"role":"assistant","content":"%s"},
                 "done":true,"done_reason":"stop","prompt_eval_count":5,"eval_count":1}
                """.formatted(content).getBytes(StandardCharsets.UTF_8);
        fakeOllama.createContext("/api/chat", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });
    }

    private ChatModel connect(Duration timeout) {
        String address = "http://localhost:" + fakeOllama.getAddress().getPort();
        return new ChatModelConfig().chatModel(new AgentProperties(
                new AgentProperties.Ai(address, "test-model", "test-embedding", 0, timeout),
                new AgentProperties.Analysis(3, Duration.ofMinutes(1)),
                new AgentProperties.Search(5, 0.7)));
    }
}
