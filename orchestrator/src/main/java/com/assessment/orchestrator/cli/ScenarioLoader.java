package com.assessment.orchestrator.cli;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Dag;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Loads a {@code resources/scenarios/<id>.yaml} file into a {@link Dag}. */
public final class ScenarioLoader {

    /** {@code requirement} is the raw text {@code RequirementsAgent} is constructed with. */
    public record ScenarioDefinition(String scenarioId, String requirement, Dag dag) {
    }

    public ScenarioDefinition load(Path yamlPath) {
        try (InputStream in = Files.newInputStream(yamlPath)) {
            Yaml yaml = new Yaml();
            Map<String, Object> root = yaml.load(in);
            String scenarioId = (String) root.get("scenarioId");
            String requirement = ((String) root.get("requirement")).strip();

            @SuppressWarnings("unchecked")
            Map<String, Object> rawNodes = (Map<String, Object>) root.get("nodes");
            Map<String, Node> nodes = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : rawNodes.entrySet()) {
                @SuppressWarnings("unchecked")
                Map<String, Object> rawNode = (Map<String, Object>) entry.getValue();
                nodes.put(entry.getKey(), parseNode(entry.getKey(), rawNode));
            }

            Dag dag = new Dag(scenarioId, nodes);
            dag.validateAcyclic();
            return new ScenarioDefinition(scenarioId, requirement, dag);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to load scenario from " + yamlPath, e);
        }
    }

    private Node parseNode(String id, Map<String, Object> raw) {
        AgentType type = AgentType.valueOf((String) raw.get("type"));
        Set<String> dependsOn = new LinkedHashSet<>(asStringList(raw.get("dependsOn")));
        List<String> entryGateIds = asStringList(raw.get("entryGateIds"));
        List<String> exitGateIds = asStringList(raw.get("exitGateIds"));

        @SuppressWarnings("unchecked")
        Map<String, Object> rawRetryPolicy = (Map<String, Object>) raw.get("retryPolicy");
        RetryPolicy retryPolicy = new RetryPolicy(
                ((Number) rawRetryPolicy.get("maxAttempts")).intValue(),
                ((Number) rawRetryPolicy.get("backoffMs")).longValue(),
                Boolean.TRUE.equals(rawRetryPolicy.get("rollbackOnExhaustion")));

        boolean requiresApproval = Boolean.TRUE.equals(raw.get("requiresApproval"));
        ImpactLevel impactLevel = ImpactLevel.valueOf((String) raw.get("impactLevel"));

        return new Node(id, type, dependsOn, entryGateIds, exitGateIds, retryPolicy, requiresApproval, impactLevel);
    }

    @SuppressWarnings("unchecked")
    private static List<String> asStringList(Object raw) {
        return raw == null ? List.of() : (List<String>) raw;
    }
}
