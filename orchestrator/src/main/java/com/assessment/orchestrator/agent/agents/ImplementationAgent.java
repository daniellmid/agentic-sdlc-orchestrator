package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.llm.LlmClient;

import java.nio.file.Path;

/** DESIGN.md §5: design + OpenAPI in, Java source written into target-app/ out. */
public final class ImplementationAgent extends AbstractLlmAgent {

    public ImplementationAgent(LlmClient llmClient, Path targetAppRoot, Path generatedRoot) {
        super(llmClient, targetAppRoot, generatedRoot, true);
    }

    @Override
    public AgentType type() {
        return AgentType.IMPLEMENTATION;
    }

    @Override
    protected String rolePrompt() {
        return """
                You are the Implementation agent in an agentic SDLC orchestrator.
                Read the component design and OpenAPI spec below and produce Java source for
                generated/, a run-artifact directory holding the source for a Spring Boot 3.x REST
                API — never write into target-app/ directly. Follow constructor injection, no field
                @Autowired, services throw ApplicationException rather than touching
                ResponseEntity/HttpStatus, and controllers delegate to services. Never hardcode
                credentials. Cite the upstream design decision(s) your choices build on.
                """;
    }
}
