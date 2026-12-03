package com.nineseed.alchesay.tracker.workflow.step;

import com.nineseed.alchesay.tracker.event.CapturedValue;
import com.nineseed.alchesay.tracker.event.ValueReference;
import com.nineseed.alchesay.tracker.workflow.Context;

import java.util.Set;

public interface Step {
    StepState getState();
    boolean isDone();
    boolean hasStarted();
    void execute(Context context);
    void addValueReference(ValueReference valueReference);
    Set<CapturedValue> getCapturedValues();
}
