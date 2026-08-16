package com.assessment.orchestrator.llm;

import com.assessment.orchestrator.OrchestrationException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Optional;

/**
 * DESIGN.md §5. Decorates an {@link LlmClient} with a read-through cache and
 * bounded retry. A cache hit skips the delegate entirely; a miss retries the
 * delegate up to {@value #MAX_ATTEMPTS} times with exponential backoff, and
 * — if the cache directory gained an entry for this key while retrying —
 * falls back to it rather than propagating the failure. Cache entries are
 * committed under {@code cache/<sha256(system+user)>.json}, one file per
 * distinct prompt pair, written only on success.
 *
 * <p>DESIGN.md §5 also mentions emitting a WARN-level audit event on
 * fallback. {@code llm/} still has no dependency on {@code journal/} —
 * instead this class reports each outcome to an {@link LlmCallListener},
 * which a caller in {@code agent/} can use to journal it. It already knows
 * which path a call took, so it simply reports rather than being observed
 * from outside.
 */
public final class CachedFallbackClient implements LlmClient {

    private static final int MAX_ATTEMPTS = 3;
    private static final long INITIAL_BACKOFF_MS = 100;

    private final LlmClient delegate;
    private final Path cacheDir;
    private final LlmCallListener listener;
    private final ObjectMapper mapper = new ObjectMapper();

    public CachedFallbackClient(LlmClient delegate, Path cacheDir) {
        this(delegate, cacheDir, LlmCallListener.NO_OP);
    }

    public CachedFallbackClient(LlmClient delegate, Path cacheDir, LlmCallListener listener) {
        this.delegate = delegate;
        this.cacheDir = cacheDir;
        this.listener = listener == null ? LlmCallListener.NO_OP : listener;
    }

    static String cacheKey(String system, String user) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((system + user).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new OrchestrationException("SHA-256 is not available", e);
        }
    }

    @Override
    public String complete(String system, String user) {
        return complete(system, user, false);
    }

    /**
     * {@code bypassCache}: true when the caller (a node retry) cannot afford
     * to replay a previously-failed response. Skips both the initial
     * cache-hit short-circuit and the exhausted-retries fallback-to-cache —
     * a bypass means "give me something fresh or nothing," never a stale
     * replay.
     */
    @Override
    public String complete(String system, String user, boolean bypassCache) {
        String key = cacheKey(system, user);
        Path cacheFile = cacheDir.resolve(key + ".json");

        if (!bypassCache) {
            Optional<String> cached = readCache(cacheFile);
            if (cached.isPresent()) {
                listener.onCacheHit(key);
                return cached.get();
            }
        }

        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            long start = System.nanoTime();
            try {
                String response = delegate.complete(system, user);
                writeCache(cacheFile, response);
                listener.onFreshCall(key, (System.nanoTime() - start) / 1_000_000);
                return response;
            } catch (RuntimeException e) {
                lastFailure = e;
                if (attempt < MAX_ATTEMPTS) {
                    backoff(attempt);
                }
            }
        }

        if (!bypassCache) {
            Optional<String> fallback = readCache(cacheFile);
            if (fallback.isPresent()) {
                listener.onFallback(key, MAX_ATTEMPTS, lastFailure == null ? null : lastFailure.getMessage());
                return fallback.get();
            }
        }
        throw new OrchestrationException(
                "LLM request failed after " + MAX_ATTEMPTS + " attempts and no cached response exists", lastFailure);
    }

    private Optional<String> readCache(Path cacheFile) {
        if (!Files.exists(cacheFile)) {
            return Optional.empty();
        }
        try {
            JsonNode node = mapper.readTree(cacheFile.toFile());
            return Optional.of(node.path("response").asText());
        } catch (IOException e) {
            throw new OrchestrationException("Failed to read cache file " + cacheFile, e);
        }
    }

    private void writeCache(Path cacheFile, String response) {
        try {
            Files.createDirectories(cacheDir);
            Files.writeString(cacheFile, mapper.writeValueAsString(Map.of("response", response)));
        } catch (IOException e) {
            throw new OrchestrationException("Failed to write cache file " + cacheFile, e);
        }
    }

    private static void backoff(int attempt) {
        long delayMs = INITIAL_BACKOFF_MS * (1L << (attempt - 1));
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OrchestrationException("Interrupted during LLM retry backoff", e);
        }
    }
}
