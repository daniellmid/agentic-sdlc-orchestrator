package com.assessment.orchestrator.policy;

/** A single rule hit, ready to become a {@code POLICY_VIOLATION} audit event. */
public record PolicyViolation(String ruleId, Severity severity, String message, String filePath) {
}
