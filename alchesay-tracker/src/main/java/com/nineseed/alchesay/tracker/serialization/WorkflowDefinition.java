package com.nineseed.alchesay.tracker.serialization;

import com.nineseed.alchesay.tracker.workflow.Workflow;
import lombok.NonNull;

import java.util.List;

/**
 * The serialized form of a {@link Workflow}, e.g.
 * {@code { "name": "customer_order", "steps": ["new_customer_order", "payment_received"] }}.
 *
 * @param name  the workflow's name
 * @param steps the names of the workflow's steps, in order, as defined in {@link WorkflowDefinitions#steps()}
 */
public record WorkflowDefinition(@NonNull String name, @NonNull List<String> steps) {
    public WorkflowDefinition {
        steps = List.copyOf(steps);
    }
}
