package com.nineseed.alchesay.tracker.serialization;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.workflow.step.Step;

/**
 * The serialized form of a {@link Step}.
 * <p>
 * The JSON {@code "type"} property picks the implementation; a step without one is a
 * {@link WaitForEventStepDefinition}. To add a step type, add a record implementing this interface and list it
 * in {@link JsonSubTypes} below.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", defaultImpl = WaitForEventStepDefinition.class)
@JsonSubTypes({
        @JsonSubTypes.Type(value = WaitForEventStepDefinition.class, name = WaitForEventStepDefinition.TYPE)
})
public interface StepDefinition {
    /**
     * @return the step's name, which workflows use to refer to it
     */
    String name();

    /**
     * Creates a new step from this definition. Each call returns a new instance, since steps hold state.
     *
     * @param registrar the registrar the step registers for events with
     * @return a new step in its initial state
     */
    Step toStep(EventRegistrar registrar);
}
