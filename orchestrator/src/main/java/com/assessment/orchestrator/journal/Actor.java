package com.assessment.orchestrator.journal;

/** Who caused an {@link AuditEvent}. DESIGN.md §2.4. */
public enum Actor {
    AGENT,
    HUMAN,
    SYSTEM
}
