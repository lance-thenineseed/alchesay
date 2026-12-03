package com.nineseed.alchesay.tracker.workflow.step;

import com.nineseed.alchesay.tracker.event.CapturedValue;
import com.nineseed.alchesay.tracker.event.ValueReference;
import com.nineseed.alchesay.tracker.workflow.Context;
import lombok.Getter;
import lombok.NonNull;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.nineseed.alchesay.tracker.workflow.step.StepState.*;

/**
 * A base {@link Step} that tracks its own state and captures values from events.
 * <p>
 * Add {@link ValueReference}s with {@link #addValueReference}; each call to {@link #capture} then resolves
 * every reference against the document and stores the results both on the step and in the {@link Context}. A capture replaces any earlier value with the same name, and a
 * reference whose path is not in the document is skipped, leaving any earlier value in place.
 */
public abstract class BasicStep implements Step {
    private final List<ValueReference> valueReferences = new CopyOnWriteArrayList<>();
    private final Map<String, CapturedValue> capturedValues = new ConcurrentHashMap<>();
    private final StepListener stepListener;

    @Getter
    private volatile StepState state = READY;

    protected void setState(StepState state) {
        stepListener.preStateChange(this, state, this.state);
        StepState oldState = this.state;
        this.state = state;
        stepListener.postStateChange(this, this.state, oldState);
    }

    public BasicStep() {
        this(new StepListener() { });
    }

    protected BasicStep(@NonNull StepListener stepListener) {
        this.stepListener = stepListener;
    }

    /**
     * @return a snapshot of the values captured so far, at most one per name
     */
    @Override
    public Set<CapturedValue> getCapturedValues() {
        return Set.copyOf(capturedValues.values());
    }

    /**
     * Adds a reference to capture from each document passed to {@link #capture}.
     *
     * @param valueReference the value to capture
     */
    @Override
    public void addValueReference(@NonNull ValueReference valueReference) {
        valueReferences.add(valueReference);
    }

    /**
     * Captures every value reference from {@code rootNode}, storing each value on this step and in
     * {@code context}.
     *
     * @param context  the context to store the captured values in
     * @param rootNode the document to capture values from
     */
    protected void capture(@NonNull Context context, @NonNull JsonNode rootNode) {
        List<CapturedValue> captured = new ArrayList<>();
        for (ValueReference valueReference : valueReferences) {
            CapturedValue value = valueReference.capture(rootNode);
            if (value.value() != CapturedValue.MISSING_VALUE) {
                captured.add(value);
            }
        }
        captured.forEach(value -> capturedValues.put(value.name(), value));
        context.putAll(captured);
    }

    @Override
    public boolean isDone() {
        return state == COMPLETED || state == FAILED;
    }

    @Override
    public boolean hasStarted() {
        return state != READY;
    }
}
