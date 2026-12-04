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
    /** The listener given at construction first, then those added with {@link #addStepListener}, in order. */
    private final List<StepListener> stepListeners = new CopyOnWriteArrayList<>();
    @Getter
    private final String name;

    @Getter
    private volatile StepState state = READY;

    /**
     * Changes the state, calling every listener's {@link StepListener#preStateChange} before the change and
     * {@link StepListener#postStateChange} after it.
     */
    protected void setState(StepState state) {
        StepState oldState = this.state;
        // Snapshot, so a listener added during this change gets neither call
        List<StepListener> listeners = List.copyOf(stepListeners);
        listeners.forEach(listener -> listener.preStateChange(this, state, oldState));
        this.state = state;
        listeners.forEach(listener -> listener.postStateChange(this, state, oldState));
    }

    public BasicStep(String name) {
        this(name, new StepListener() { });
    }

    public BasicStep(@NonNull String name, @NonNull StepListener stepListener) {
        this.stepListeners.add(stepListener);
        this.name = name;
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
     * Adds a listener to be notified of state changes, after any listeners already added. A listener added during
     * a state change is notified from the next change on.
     *
     * @param stepListener the listener to add
     */
    @Override
    public void addStepListener(@NonNull StepListener stepListener) {
        stepListeners.add(stepListener);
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
