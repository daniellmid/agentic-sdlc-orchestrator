package com.assessment.orchestrator.llm;

/**
 * Observes the outcome of a {@link CachedFallbackClient} call without it
 * needing any dependency on how that outcome gets recorded — {@code llm/}
 * stays free of a dependency on {@code journal/}; callers (e.g. {@code agent/})
 * decide what to do with each notification.
 */
public interface LlmCallListener {

    LlmCallListener NO_OP = new LlmCallListener() {
        @Override
        public void onCacheHit(String cacheKey) {
        }

        @Override
        public void onFallback(String cacheKey, int attempts, String lastError) {
        }

        @Override
        public void onFreshCall(String cacheKey, long latencyMs) {
        }
    };

    void onCacheHit(String cacheKey);

    void onFallback(String cacheKey, int attempts, String lastError);

    void onFreshCall(String cacheKey, long latencyMs);
}
