package com.nineseed.alchesay.tracker.workflow.step;

import com.nineseed.alchesay.tracker.rules.Rule;

public interface WaitForEventStepListener extends StepListener {
    default void preCheckEvents(WaitForEventStep step){}
    default void postCheckEvents(WaitForEventStep step){}
    default void preRegisterForEvent(WaitForEventStep step, Rule rule){}
    default void postRegisterForEvent(WaitForEventStep step, Rule rule){}
}
