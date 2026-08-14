package com.assessment.orchestrator.gate;

/** DESIGN.md §4. */
public record GateResult(boolean passed, String ruleId, String message) {
}
