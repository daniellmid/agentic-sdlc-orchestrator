package com.assessment.orchestrator.agent;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.journal.Actor;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalWriter;
import com.assessment.orchestrator.llm.LlmCallListener;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Map;

/**
 * Journals {@link LlmCallListener} notifications. Only {@link #onFallback}
 * is audit-worthy per §4.4 — a cache hit or a fresh call is the expected
 * path and would just add noise to the journal.
 */
public final class JournalingLlmCallListener implements LlmCallListener {

    private final JournalWriter writer;
    private final String runId;
    private final ObjectMapper mapper = new ObjectMapper();

    public JournalingLlmCallListener(JournalWriter writer, String runId) {
        this.writer = writer;
        this.runId = runId;
    }

    @Override
    public void onCacheHit(String cacheKey) {
        // Expected path — not audit-worthy.
    }

    @Override
    public void onFreshCall(String cacheKey, long latencyMs) {
        // Expected path — not audit-worthy.
    }

    @Override
    public void onFallback(String cacheKey, int attempts, String lastError) {
        String detail;
        try {
            detail = mapper.writeValueAsString(Map.of(
                    "severity", "WARN",
                    "cacheKey", cacheKey,
                    "lastError", lastError == null ? "" : lastError));
        } catch (IOException e) {
            throw new OrchestrationException("Failed to serialize LLM_FALLBACK payload", e);
        }
        writer.append(runId, null, EventType.LLM_FALLBACK, attempts, Actor.SYSTEM, detail, null);
    }
}
