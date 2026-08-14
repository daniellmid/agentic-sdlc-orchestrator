package com.assessment.orchestrator.journal;

/**
 * DESIGN.md §2.4, plus {@code LLM_FALLBACK} — added when the llm/ build
 * closed a gap: {@code CachedFallbackClient} falling back to a cached
 * response is a resilience event with no home among the original 21
 * constants, and §4.4 requires it to be demonstrable in the audit trail.
 */
public enum EventType {
    RUN_STARTED, NODE_READY, NODE_STARTED, NODE_PASSED, NODE_FAILED,
    GATE_ENTRY_PASSED, GATE_ENTRY_BLOCKED, GATE_EXIT_PASSED, GATE_EXIT_BLOCKED,
    POLICY_VIOLATION, RETRY_SCHEDULED, ROLLBACK_STARTED, ROLLBACK_COMPLETED,
    APPROVAL_REQUESTED, APPROVAL_GRANTED, APPROVAL_DENIED,
    DECISION_RECORDED, REPLAN_TRIGGERED, NODE_MARKED_STALE,
    SAFE_STOP, RUN_COMPLETED, RUN_FAILED,
    LLM_FALLBACK
}
