package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.RunContext;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * COVERAGE_MIN: parses the Jacoco XML report at {@code reportPath}, reads
 * the {@code counter} type's covered/missed totals, and compares the ratio
 * to {@code threshold}. A missing report honours {@code onReportMissing} —
 * {@code BLOCK} fails closed rather than silently passing.
 *
 * <p>{@code reportPath} may carry a {@code {module}} placeholder (see
 * policies.yaml's CONV-005) since the same rule applies to both
 * {@code orchestrator} and {@code target-app}. It's resolved here from the
 * result's own artifacts — {@code target-app/...} paths mean the
 * {@code target-app} module, anything else means {@code orchestrator} —
 * before the path is ever used to check existence or build a message, so a
 * violation never surfaces the literal, unresolved placeholder.
 */
public final class CoverageMinRule implements PolicyRuleEvaluator {

    private static final String MODULE_PLACEHOLDER = "{module}";
    private static final String TARGET_APP_PREFIX = "target-app/";

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        String resolvedReportPath = resolveModule(rule.reportPath(), result);
        Path reportPath = Path.of(resolvedReportPath);
        if (!Files.exists(reportPath)) {
            if ("BLOCK".equals(rule.onReportMissing())) {
                return List.of(new PolicyViolation(rule.id(), rule.severity(),
                        "Coverage report missing at " + reportPath + "; failing closed per onReportMissing=BLOCK",
                        resolvedReportPath));
            }
            return List.of();
        }

        double ratio = parseCoverageRatio(reportPath, rule.counter());
        if (ratio < rule.threshold()) {
            return List.of(new PolicyViolation(rule.id(), rule.severity(),
                    String.format("%s coverage %.1f%% is below threshold %.1f%%",
                            rule.counter(), ratio * 100, rule.threshold() * 100),
                    resolvedReportPath));
        }
        return List.of();
    }

    private String resolveModule(String reportPathTemplate, AgentResult result) {
        if (!reportPathTemplate.contains(MODULE_PLACEHOLDER)) {
            return reportPathTemplate;
        }
        boolean isTargetApp = result.artifacts().stream()
                .map(Artifact::path)
                .anyMatch(path -> path.startsWith(TARGET_APP_PREFIX));
        String module = isTargetApp ? "target-app" : "orchestrator";
        return reportPathTemplate.replace(MODULE_PLACEHOLDER, module);
    }

    private double parseCoverageRatio(Path reportPath, String counterType) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(reportPath.toFile());
            Element root = document.getDocumentElement();

            org.w3c.dom.NodeList children = root.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                org.w3c.dom.Node child = children.item(i);
                if (child instanceof Element element && "counter".equals(element.getTagName())
                        && counterType.equals(element.getAttribute("type"))) {
                    int missed = Integer.parseInt(element.getAttribute("missed"));
                    int covered = Integer.parseInt(element.getAttribute("covered"));
                    int total = missed + covered;
                    return total == 0 ? 1.0 : (double) covered / total;
                }
            }
            throw new OrchestrationException("No " + counterType + " counter found in " + reportPath);
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new OrchestrationException("Failed to parse Jacoco report at " + reportPath, e);
        }
    }
}
