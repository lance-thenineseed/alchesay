package com.nineseed.alchesay.tracker.serialization;

import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.workflow.step.WaitForEventStep;
import lombok.NonNull;

import java.util.List;

/**
 * The serialized form of a {@link WaitForEventStep}, e.g.
 * <pre>{@code
 * {
 *   "type": "waitForEvent",
 *   "name": "new_customer_order",
 *   "rule": { "type": "match", "match": { "path": "/event/name", "value": "new_customer_order" } },
 *   "values": [ { "name": "orderId", "path": "/event/order_id" } ]
 * }
 * }</pre>
 * {@code "type"} is optional, since this is the default step type, and so is {@code "values"}.
 *
 * @param name   the step's name
 * @param rule   the rule an event must match to complete the step
 * @param values the values to capture from the matching event; {@code null} is treated as empty
 */
public record WaitForEventStepDefinition(@NonNull String name, @NonNull RuleDefinition rule,
                                         List<ValueDefinition> values) implements StepDefinition {
    /** The JSON {@code "type"} of this step. */
    public static final String TYPE = "waitForEvent";

    public WaitForEventStepDefinition {
        values = values == null ? List.of() : List.copyOf(values);
    }

    @Override
    public WaitForEventStep toStep(@NonNull EventRegistrar registrar) {
        WaitForEventStep step = new WaitForEventStep(name, rule.toRule(), registrar);
        values.forEach(value -> step.addValueReference(value.toValueReference()));
        return step;
    }
}
