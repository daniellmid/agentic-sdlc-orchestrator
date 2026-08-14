package com.assessment.orchestrator.graph;

import com.assessment.orchestrator.OrchestrationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DagTest {

    private static Node node(String id, String... dependsOn) {
        return new Node(
                id,
                AgentType.IMPLEMENTATION,
                Set.of(dependsOn),
                java.util.List.of(),
                java.util.List.of(),
                new RetryPolicy(1, 0L, false),
                false,
                ImpactLevel.LOW
        );
    }

    @Test
    void validateAcyclic_whenGraphHasCycle_throwsOrchestrationException() {
        Node a = node("a", "b");
        Node b = node("b", "a");
        Dag dag = new Dag("scenario", Map.of("a", a, "b", b));

        assertThrows(OrchestrationException.class, dag::validateAcyclic);
    }

    @Test
    void executionLevels_whenNodesAreIndependent_groupsThemIntoTheSameLevel() {
        Node a = node("a");
        Node b = node("b");
        Dag dag = new Dag("scenario", Map.of("a", a, "b", b));

        List<Set<String>> levels = dag.executionLevels();

        assertEquals(1, levels.size());
        assertEquals(Set.of("a", "b"), levels.get(0));
    }

    @Test
    void executionLevels_whenNodeDependsOnAnother_putsItInALaterLevelThanItsDependency() {
        Node a = node("a");
        Node b = node("b", "a");
        Dag dag = new Dag("scenario", Map.of("a", a, "b", b));

        List<Set<String>> levels = dag.executionLevels();

        int levelOfA = indexOfLevelContaining(levels, "a");
        int levelOfB = indexOfLevelContaining(levels, "b");
        assertTrue(levelOfB > levelOfA);
    }

    private static int indexOfLevelContaining(List<Set<String>> levels, String nodeId) {
        for (int i = 0; i < levels.size(); i++) {
            if (levels.get(i).contains(nodeId)) {
                return i;
            }
        }
        throw new AssertionError("node not found in any level: " + nodeId);
    }
}
