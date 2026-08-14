package com.assessment.orchestrator.agent.agents;

import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.llm.LlmClient;

import java.nio.file.Path;

/** DESIGN.md §5: source + spec in, JUnit unit/integration tests out. */
public final class TestAgent extends AbstractLlmAgent {

    public TestAgent(LlmClient llmClient, Path targetAppRoot) {
        super(llmClient, targetAppRoot);
    }

    @Override
    public AgentType type() {
        return AgentType.TEST;
    }

    @Override
    protected String rolePrompt() {
        return """
                You are the Test agent in an agentic SDLC orchestrator.
                Read the source and spec below and produce JUnit 5 unit and integration tests
                under target-app/. Name test methods methodName_stateUnderTest_expectedBehavior.
                Use @ExtendWith(MockitoExtension.class), @Mock dependencies, @InjectMocks the
                subject. Cite the upstream decision(s) your test strategy builds on.
                """;
    }
}
