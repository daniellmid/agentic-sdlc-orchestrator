package com.assessment.orchestrator.llm;

import com.assessment.orchestrator.OrchestrationException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * DESIGN.md §5. Talks to the Anthropic Messages API over {@link HttpClient}.
 * The API key is read once from {@code ANTHROPIC_API_KEY} and held only in
 * memory as an outgoing request header — it is never written to a log line
 * or included in an exception message anywhere in this class.
 */
public final class ClaudeClient implements LlmClient {

    private static final String DEFAULT_API_URL = "https://api.anthropic.com/v1/messages";
    private static final String MODEL = "claude-sonnet-4-5";
    private static final String API_KEY_ENV = "ANTHROPIC_API_KEY";
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    // 4096 truncated ArchitectureAgent's response mid-JSON on the first live run.
    private static final int MAX_TOKENS = 8192;

    private final HttpClient httpClient;
    private final URI apiUrl;
    private final String apiKey;
    private final ObjectMapper mapper = new ObjectMapper();

    public ClaudeClient() {
        this(HttpClient.newHttpClient(), URI.create(DEFAULT_API_URL), requireApiKey());
    }

    /** Package-visible seam for tests: inject a client, a local endpoint, and a non-real key. */
    ClaudeClient(HttpClient httpClient, URI apiUrl, String apiKey) {
        this.httpClient = httpClient;
        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
    }

    private static String requireApiKey() {
        String key = System.getenv(API_KEY_ENV);
        if (key == null || key.isBlank()) {
            throw new OrchestrationException(API_KEY_ENV + " environment variable is not set");
        }
        return key;
    }

    @Override
    public String complete(String system, String user) {
        String requestBody = buildRequestBody(system, user);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(apiUrl)
                .header("x-api-key", apiKey)
                .header("anthropic-version", ANTHROPIC_VERSION)
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new OrchestrationException("Claude API request failed: I/O error", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OrchestrationException("Claude API request was interrupted", e);
        }

        if (response.statusCode() != 200) {
            throw new OrchestrationException(
                    "Claude API request failed with status " + response.statusCode() + ": " + response.body());
        }
        return extractText(response.body());
    }

    private String buildRequestBody(String system, String user) {
        try {
            Map<String, Object> body = Map.of(
                    "model", MODEL,
                    "max_tokens", MAX_TOKENS,
                    "system", system,
                    "messages", List.of(Map.of("role", "user", "content", user)));
            return mapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to serialize Claude API request", e);
        }
    }

    private String extractText(String responseBody) {
        try {
            JsonNode root = mapper.readTree(responseBody);
            return root.path("content").get(0).path("text").asText();
        } catch (IOException | NullPointerException e) {
            throw new OrchestrationException("Failed to parse Claude API response", e);
        }
    }
}
