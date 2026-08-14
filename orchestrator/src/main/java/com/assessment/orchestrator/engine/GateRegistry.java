package com.assessment.orchestrator.engine;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.gate.Gate;

import java.util.List;
import java.util.Map;

/** Maps {@code Node.entryGateIds}/{@code exitGateIds} to {@link Gate} implementations. */
public final class GateRegistry {

    private final Map<String, Gate> gates;

    public GateRegistry(Map<String, Gate> gates) {
        this.gates = Map.copyOf(gates);
    }

    public List<Gate> resolve(List<String> gateIds) {
        return gateIds.stream().map(this::resolveOne).toList();
    }

    private Gate resolveOne(String gateId) {
        Gate gate = gates.get(gateId);
        if (gate == null) {
            throw new OrchestrationException("Unknown gate id: " + gateId);
        }
        return gate;
    }
}
