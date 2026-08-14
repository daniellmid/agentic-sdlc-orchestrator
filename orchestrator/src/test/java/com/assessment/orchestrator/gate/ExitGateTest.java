package com.assessment.orchestrator.gate;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExitGateTest {

    private static Node node() {
        return new Node("architecture", AgentType.ARCHITECTURE, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void check_whenNodeProducedAnArtifact_passes() {
        RunContext ctx = new RunContext(
                Map.of("architecture", new Artifact("architecture", "openapi", "target-app/openapi.yaml", "hash")),
                List.of());

        GateResult result = new ExitGate().check(node(), ctx);

        assertTrue(result.passed());
    }

    @Test
    void check_whenNodeProducedNoArtifact_blocks() {
        RunContext ctx = new RunContext(Map.of(), List.of());

        GateResult result = new ExitGate().check(node(), ctx);

        assertFalse(result.passed());
    }
}
