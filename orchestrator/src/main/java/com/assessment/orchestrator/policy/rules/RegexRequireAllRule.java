package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * REGEX_REQUIRE_ALL: every in-scope file must contain a match of
 * {@code pattern}, checked individually against its own content on disk —
 * see {@link ArtifactContent}. Each non-compliant file gets its own
 * violation naming it, rather than one aggregate message; a file that
 * hasn't been written yet counts as non-compliant, same as one whose
 * content lacks the pattern.
 */
public final class RegexRequireAllRule implements PolicyRuleEvaluator {

    private final Path targetAppRoot;

    public RegexRequireAllRule(Path targetAppRoot) {
        this.targetAppRoot = targetAppRoot;
    }

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        List<Artifact> scoped = GlobScope.scopedArtifacts(rule.scope(), result.artifacts());
        if (scoped.isEmpty()) {
            return List.of();
        }
        Pattern pattern = Pattern.compile(rule.pattern());
        List<PolicyViolation> violations = new ArrayList<>();
        for (Artifact artifact : scoped) {
            String content = ArtifactContent.read(targetAppRoot, artifact);
            boolean matches = content != null && pattern.matcher(content).find();
            if (!matches) {
                violations.add(new PolicyViolation(rule.id(), rule.severity(),
                        rule.description() + " (no match in " + artifact.path() + ")", artifact.path()));
            }
        }
        return violations;
    }
}
