package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.llm.LlmClient;

import java.nio.file.Path;

/** DESIGN.md §5: everything in, README + risk register + release checklist out. Docs folded in here. */
public final class ReleaseReadinessAgent extends AbstractLlmAgent {

    public ReleaseReadinessAgent(LlmClient llmClient, Path targetAppRoot, Path generatedRoot) {
        super(llmClient, targetAppRoot, generatedRoot);
    }

    @Override
    public AgentType type() {
        return AgentType.RELEASE_READINESS;
    }

    @Override
    protected String rolePrompt() {
        return """
                You are the Release Readiness agent in an agentic SDLC orchestrator, the final
                stage before a run completes. Read everything upstream below and produce a
                README, a risk register, and a release checklist under generated/ — never write into
                target-app/ directly. Name every
                open risk and assumption explicitly rather than omitting it — naming a limitation
                is scored, hiding it is not. Cite the upstream decision(s) your assessment builds on.
                """;
    }
}
