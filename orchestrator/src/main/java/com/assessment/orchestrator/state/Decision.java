package com.assessment.orchestrator.state;

import java.util.List;

/** DESIGN.md §2.3. {@code derivedFrom} is the decision-lineage chain. */
public record Decision(
        String decisionId,
        String nodeId,
        String question,
        String choice,
        String rationale,
        List<String> derivedFrom
) {
}
