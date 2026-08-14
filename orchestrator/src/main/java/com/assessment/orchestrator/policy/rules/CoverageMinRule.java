package com.assessment.orchestrator.policy.rules;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.PolicyViolation;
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
 */
public final class CoverageMinRule implements PolicyRuleEvaluator {

    @Override
    public List<PolicyViolation> evaluate(PolicyRule rule, Node node, RunContext priorContext, AgentResult result) {
        Path reportPath = Path.of(rule.reportPath());
        if (!Files.exists(reportPath)) {
            if ("BLOCK".equals(rule.onReportMissing())) {
                return List.of(new PolicyViolation(rule.id(), rule.severity(),
                        "Coverage report missing at " + reportPath + "; failing closed per onReportMissing=BLOCK",
                        rule.reportPath()));
            }
            return List.of();
        }

        double ratio = parseCoverageRatio(reportPath, rule.counter());
        if (ratio < rule.threshold()) {
            return List.of(new PolicyViolation(rule.id(), rule.severity(),
                    String.format("%s coverage %.1f%% is below threshold %.1f%%",
                            rule.counter(), ratio * 100, rule.threshold() * 100),
                    rule.reportPath()));
        }
        return List.of();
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
