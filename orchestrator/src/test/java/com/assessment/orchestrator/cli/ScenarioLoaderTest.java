package com.assessment.orchestrator.cli;

import com.assessment.orchestrator.graph.Dag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioLoaderTest {

    private static Path scenarioPath(String id) {
        return Path.of("src", "main", "resources", "scenarios", id + ".yaml");
    }

    @ParameterizedTest
    @ValueSource(strings = {"greenfield", "brownfield", "ambiguous"})
    void load_whenGivenScenarioYaml_loadsIntoValidAcyclicDag(String scenarioId) {
        ScenarioLoader.ScenarioDefinition definition = new ScenarioLoader().load(scenarioPath(scenarioId));

        assertFalse(definition.dag().nodes().isEmpty());
        assertDoesNotThrow(() -> definition.dag().validateAcyclic());
        assertTrue(definition.requirement().length() > 0);
    }

    @Test
    void load_whenGreenfield_putsTestAndReleaseInSameExecutionLevel() {
        ScenarioLoader.ScenarioDefinition definition = new ScenarioLoader().load(scenarioPath("greenfield"));
        Dag dag = definition.dag();

        List<Set<String>> levels = dag.executionLevels();
        Set<String> levelWithTest = levels.stream().filter(level -> level.contains("test")).findFirst().orElseThrow();

        assertTrue(levelWithTest.contains("release"));
    }
}
