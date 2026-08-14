package com.assessment.orchestrator.engine;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.gate.Gate;
import com.assessment.orchestrator.gate.GateResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;

class GateRegistryTest {

    private static final Gate ALWAYS_PASS = (node, ctx) -> new GateResult(true, "TEST-001", "ok");

    @Test
    void resolve_whenGateIdIsRegistered_returnsTheGate() {
        GateRegistry registry = new GateRegistry(Map.of("TEST-001", ALWAYS_PASS));

        List<Gate> resolved = registry.resolve(List.of("TEST-001"));

        assertEquals(1, resolved.size());
        assertSame(ALWAYS_PASS, resolved.get(0));
    }

    @Test
    void resolve_whenGateIdIsUnknown_throwsOrchestrationException() {
        GateRegistry registry = new GateRegistry(Map.of());

        assertThrows(OrchestrationException.class, () -> registry.resolve(List.of("NO-SUCH-GATE")));
    }
}
