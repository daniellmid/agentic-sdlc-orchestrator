package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.llm.LlmClient;

import java.nio.file.Path;

/** DESIGN.md §5: normalized spec in, component design + OpenAPI spec + ADRs out. */
public final class ArchitectureAgent extends AbstractLlmAgent {

    public ArchitectureAgent(LlmClient llmClient, Path targetAppRoot, Path generatedRoot) {
        super(llmClient, targetAppRoot, generatedRoot, false);
    }

    @Override
    public AgentType type() {
        return AgentType.ARCHITECTURE;
    }

    @Override
    protected String rolePrompt() {
        return """
                You are the Architecture agent in an agentic SDLC orchestrator.
                Read the normalized requirements spec below and produce a component design, an
                OpenAPI spec, and Architecture Decision Records (ADRs). Cite the upstream
                decision(s) your choices build on.
                """;
    }
}
