package com.assessment.orchestrator.policy;

import com.assessment.orchestrator.graph.AgentType;

import java.util.List;

/**
 * Matches the shape of a rule entry in {@code policies.yaml} field for field.
 * Only {@code threshold} is genuinely optional (COVERAGE_MIN only); the
 * loader leaves it {@code null} where the YAML omits it. Fields not
 * applicable to a given {@code type} (e.g. {@code pattern} for
 * PATH_TOUCHED) are simply {@code null} for that rule.
 */
public record PolicyRule(
        String id,
        String category,
        String description,
        List<AgentType> appliesTo,
        String scope,
        String type,
        String pattern,
        Double threshold,
        String reportPath,
        String counter,
        String onReportMissing,
        Severity severity,
        String remediation
) {
}
