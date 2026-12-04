package com.nineseed.alchesay.tracker.serialization;

import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.workflow.Workflow;
import com.nineseed.alchesay.tracker.workflow.step.Step;
import lombok.NonNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A set of workflows and the steps they use, as read from JSON:
 * <pre>{@code
 * {
 *   "workflows": [ { "name": "customer_order", "steps": ["new_customer_order", ...] } ],
 *   "steps": [ { "name": "new_customer_order", "rule": { ... } }, ... ]
 * }
 * }</pre>
 * Steps are defined once and referred to by name, so several workflows can share a step definition. Each
 * workflow built from these definitions gets its own step instances.
 *
 * @param workflows the workflow definitions; {@code null} is treated as empty
 * @param steps     the step definitions; {@code null} is treated as empty
 */
public record WorkflowDefinitions(List<WorkflowDefinition> workflows, List<StepDefinition> steps) {

    /**
     * @throws IllegalArgumentException if two workflows or two steps have the same name, or a workflow refers to
     *                                  a step that is not defined
     */
    public WorkflowDefinitions {
        workflows = workflows == null ? List.of() : List.copyOf(workflows);
        steps = steps == null ? List.of() : List.copyOf(steps);

        Map<String, StepDefinition> stepsByName = indexSteps(steps);
        Map<String, WorkflowDefinition> workflowsByName = new LinkedHashMap<>();
        for (WorkflowDefinition workflow : workflows) {
            if (workflowsByName.putIfAbsent(workflow.name(), workflow) != null) {
                throw new IllegalArgumentException("Duplicate workflow name: " + workflow.name());
            }
            for (String stepName : workflow.steps()) {
                if (!stepsByName.containsKey(stepName)) {
                    throw new IllegalArgumentException(
                            "Workflow " + workflow.name() + " refers to undefined step: " + stepName);
                }
            }
        }
    }

    /**
     * Creates a new workflow, with new steps, from the definition with the given name.
     *
     * @param name      the workflow's name
     * @param registrar the registrar the workflow and its steps register for events with
     * @return a new workflow
     * @throws IllegalArgumentException if no workflow has that name
     */
    public Workflow toWorkflow(@NonNull String name, @NonNull EventRegistrar registrar) {
        WorkflowDefinition workflow = workflows.stream()
                .filter(definition -> definition.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No workflow named: " + name));
        return toWorkflow(workflow, indexSteps(steps), registrar);
    }

    /**
     * Creates a new workflow, with new steps, from each workflow definition.
     *
     * @param registrar the registrar the workflows and their steps register for events with
     * @return the new workflows, in definition order
     */
    public List<Workflow> toWorkflows(@NonNull EventRegistrar registrar) {
        Map<String, StepDefinition> stepsByName = indexSteps(steps);
        return workflows.stream().map(workflow -> toWorkflow(workflow, stepsByName, registrar)).toList();
    }

    private static Workflow toWorkflow(WorkflowDefinition workflow, Map<String, StepDefinition> stepsByName,
                                       EventRegistrar registrar) {
        List<Step> workflowSteps = workflow.steps().stream()
                .map(stepName -> stepsByName.get(stepName).toStep(registrar))
                .toList();
        return new Workflow(workflow.name(), workflowSteps, registrar);
    }

    private static Map<String, StepDefinition> indexSteps(List<StepDefinition> steps) {
        Map<String, StepDefinition> stepsByName = new LinkedHashMap<>();
        for (StepDefinition step : steps) {
            if (stepsByName.putIfAbsent(step.name(), step) != null) {
                throw new IllegalArgumentException("Duplicate step name: " + step.name());
            }
        }
        return stepsByName;
    }
}
