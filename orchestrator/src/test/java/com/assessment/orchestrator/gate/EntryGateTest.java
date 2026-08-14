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

class EntryGateTest {

    private static Node node(Set<String> dependsOn) {
        return new Node("architecture", AgentType.ARCHITECTURE, dependsOn, List.of(), List.of(),
                new RetryPolicy(1, 0L, false), false, ImpactLevel.LOW);
    }

    @Test
    void check_whenAllUpstreamArtifactsPresent_passes() {
        RunContext ctx = new RunContext(
                Map.of("requirements", new Artifact("requirements", "spec", "target-app/docs/req.md", "hash")),
                List.of());

        GateResult result = new EntryGate().check(node(Set.of("requirements")), ctx);

        assertTrue(result.passed());
    }

    @Test
    void check_whenUpstreamArtifactMissing_blocks() {
        RunContext ctx = new RunContext(Map.of(), List.of());

        GateResult result = new EntryGate().check(node(Set.of("requirements")), ctx);

        assertFalse(result.passed());
    }
}
