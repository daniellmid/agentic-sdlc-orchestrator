package com.assessment.orchestrator.llm;

import com.assessment.orchestrator.OrchestrationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CachedFallbackClientTest {

    @TempDir
    Path cacheDir;

    private static final class RecordingListener implements LlmCallListener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onCacheHit(String cacheKey) {
            events.add("hit:" + cacheKey);
        }

        @Override
        public void onFallback(String cacheKey, int attempts, String lastError) {
            events.add("fallback:" + cacheKey + ":" + attempts);
        }

        @Override
        public void onFreshCall(String cacheKey, long latencyMs) {
            events.add("fresh:" + cacheKey);
        }
    }

    @Test
    void complete_whenCacheHasEntryForKey_doesNotCallDelegate() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        LlmClient delegate = (system, user) -> {
            calls.incrementAndGet();
            throw new OrchestrationException("delegate should not be called on a cache hit");
        };
        String key = CachedFallbackClient.cacheKey("system", "user");
        Files.writeString(cacheDir.resolve(key + ".json"), "{\"response\":\"cached-answer\"}");

        CachedFallbackClient client = new CachedFallbackClient(delegate, cacheDir);
        String result = client.complete("system", "user");

        assertEquals("cached-answer", result);
        assertEquals(0, calls.get());
    }

    @Test
    void complete_whenCacheMisses_callsDelegateAndWritesCache() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        LlmClient delegate = (system, user) -> {
            calls.incrementAndGet();
            return "fresh-answer";
        };

        CachedFallbackClient client = new CachedFallbackClient(delegate, cacheDir);
        String result = client.complete("system", "user");

        assertEquals("fresh-answer", result);
        assertEquals(1, calls.get());
        Path cacheFile = cacheDir.resolve(CachedFallbackClient.cacheKey("system", "user") + ".json");
        assertTrue(Files.exists(cacheFile));
        assertTrue(Files.readString(cacheFile).contains("fresh-answer"));
    }

    @Test
    void complete_whenDelegateFailsButCacheAppearsDuringRetries_returnsCachedResponseAfterThreeAttempts() {
        AtomicInteger calls = new AtomicInteger();
        LlmClient racyDelegate = (system, user) -> {
            int attempt = calls.incrementAndGet();
            if (attempt == 1) {
                try {
                    Files.writeString(cacheDir.resolve(CachedFallbackClient.cacheKey(system, user) + ".json"),
                            "{\"response\":\"stale-cached-answer\"}");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            throw new OrchestrationException("delegate failure #" + attempt);
        };

        CachedFallbackClient client = new CachedFallbackClient(racyDelegate, cacheDir);
        String result = client.complete("system", "user");

        assertEquals(3, calls.get());
        assertEquals("stale-cached-answer", result);
    }

    @Test
    void complete_whenAllAttemptsFailAndNoCacheExists_throwsOrchestrationException() {
        AtomicInteger calls = new AtomicInteger();
        LlmClient delegate = (system, user) -> {
            calls.incrementAndGet();
            throw new OrchestrationException("boom");
        };

        CachedFallbackClient client = new CachedFallbackClient(delegate, cacheDir);

        assertThrows(OrchestrationException.class, () -> client.complete("system", "user"));
        assertEquals(3, calls.get());
    }

    @Test
    void complete_whenCacheHits_notifiesListenerOnCacheHit() throws IOException {
        LlmClient delegate = (system, user) -> {
            throw new OrchestrationException("should not be called");
        };
        String key = CachedFallbackClient.cacheKey("system", "user");
        Files.writeString(cacheDir.resolve(key + ".json"), "{\"response\":\"cached-answer\"}");
        RecordingListener listener = new RecordingListener();

        new CachedFallbackClient(delegate, cacheDir, listener).complete("system", "user");

        assertEquals(List.of("hit:" + key), listener.events);
    }

    @Test
    void complete_whenDelegateSucceeds_notifiesListenerOnFreshCall() {
        LlmClient delegate = (system, user) -> "fresh-answer";
        RecordingListener listener = new RecordingListener();
        String key = CachedFallbackClient.cacheKey("system", "user");

        new CachedFallbackClient(delegate, cacheDir, listener).complete("system", "user");

        assertEquals(List.of("fresh:" + key), listener.events);
    }

    @Test
    void complete_whenRetriesExhaustedAndCacheUsed_notifiesListenerOnFallback() {
        LlmClient racyDelegate = (system, user) -> {
            try {
                Files.writeString(cacheDir.resolve(CachedFallbackClient.cacheKey(system, user) + ".json"),
                        "{\"response\":\"stale-cached-answer\"}");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            throw new OrchestrationException("delegate failure");
        };
        RecordingListener listener = new RecordingListener();
        String key = CachedFallbackClient.cacheKey("system", "user");

        new CachedFallbackClient(racyDelegate, cacheDir, listener).complete("system", "user");

        assertEquals(List.of("fallback:" + key + ":3"), listener.events);
    }

    @Test
    void complete_whenListenerIsNull_doesNotThrow() {
        LlmClient delegate = (system, user) -> "fresh-answer";

        String result = new CachedFallbackClient(delegate, cacheDir, null).complete("system", "user");

        assertEquals("fresh-answer", result);
    }

    @Test
    void complete_whenBypassCacheIsTrue_skipsCacheHitAndCallsDelegate() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        LlmClient delegate = (system, user) -> {
            calls.incrementAndGet();
            return "fresh-retry-answer";
        };
        String key = CachedFallbackClient.cacheKey("system", "user");
        Files.writeString(cacheDir.resolve(key + ".json"), "{\"response\":\"stale-failed-answer\"}");

        CachedFallbackClient client = new CachedFallbackClient(delegate, cacheDir);
        String result = client.complete("system", "user", true);

        assertEquals("fresh-retry-answer", result);
        assertEquals(1, calls.get());
    }

    @Test
    void complete_whenBypassCacheIsFalse_stillUsesCache() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        LlmClient delegate = (system, user) -> {
            calls.incrementAndGet();
            throw new OrchestrationException("delegate should not be called on a cache hit");
        };
        String key = CachedFallbackClient.cacheKey("system", "user");
        Files.writeString(cacheDir.resolve(key + ".json"), "{\"response\":\"cached-answer\"}");

        CachedFallbackClient client = new CachedFallbackClient(delegate, cacheDir);
        String result = client.complete("system", "user", false);

        assertEquals("cached-answer", result);
        assertEquals(0, calls.get());
    }
}
