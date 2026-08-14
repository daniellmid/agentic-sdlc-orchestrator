package com.assessment.orchestrator;

/**
 * Thrown for any orchestrator-level failure (graph validation, journal I/O,
 * gate/policy violations, execution errors). The CLI catches this at the top
 * level, emits a {@code RUN_FAILED} audit event, and exits non-zero.
 */
public class OrchestrationException extends RuntimeException {

    public OrchestrationException(String message) {
        super(message);
    }

    public OrchestrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
