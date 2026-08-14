package com.assessment.orchestrator.llm;

import com.assessment.orchestrator.OrchestrationException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClaudeClientTest {

    private static final String FAKE_API_KEY = "sk-ant-test-super-secret-12345";

    private HttpServer startServer(int status, String responseBody) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        return server;
    }

    private URI apiUrl(HttpServer server) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/messages");
    }

    @Test
    void complete_whenRequestFails_apiKeyNeverAppearsInExceptionMessageOrOutput() throws IOException {
        HttpServer server = startServer(500, "{\"error\":\"internal server error\"}");
        try {
            ClaudeClient client = new ClaudeClient(HttpClient.newHttpClient(), apiUrl(server), FAKE_API_KEY);

            PrintStream originalOut = System.out;
            PrintStream originalErr = System.err;
            ByteArrayOutputStream capturedOut = new ByteArrayOutputStream();
            ByteArrayOutputStream capturedErr = new ByteArrayOutputStream();
            System.setOut(new PrintStream(capturedOut));
            System.setErr(new PrintStream(capturedErr));
            OrchestrationException thrown;
            try {
                thrown = assertThrows(OrchestrationException.class,
                        () -> client.complete("system prompt", "user prompt"));
            } finally {
                System.setOut(originalOut);
                System.setErr(originalErr);
            }

            assertFalse(messageChain(thrown).contains(FAKE_API_KEY));
            assertFalse(capturedOut.toString(StandardCharsets.UTF_8).contains(FAKE_API_KEY));
            assertFalse(capturedErr.toString(StandardCharsets.UTF_8).contains(FAKE_API_KEY));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void complete_whenServerReturns200_returnsExtractedText() throws IOException {
        String responseJson = "{\"content\":[{\"type\":\"text\",\"text\":\"hello from claude\"}]}";
        HttpServer server = startServer(200, responseJson);
        try {
            ClaudeClient client = new ClaudeClient(HttpClient.newHttpClient(), apiUrl(server), FAKE_API_KEY);

            String result = client.complete("system prompt", "user prompt");

            assertEquals("hello from claude", result);
        } finally {
            server.stop(0);
        }
    }

    private static String messageChain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        while (t != null) {
            sb.append(t.getMessage()).append(' ').append(t);
            t = t.getCause();
        }
        return sb.toString();
    }
}
