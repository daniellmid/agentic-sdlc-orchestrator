package com.assessment.orchestrator.state;

/** DESIGN.md §2.2. */
public enum NodeStatus {
    PENDING, RUNNING, PASSED, FAILED, BLOCKED, SKIPPED, ROLLED_BACK, STALE
}
