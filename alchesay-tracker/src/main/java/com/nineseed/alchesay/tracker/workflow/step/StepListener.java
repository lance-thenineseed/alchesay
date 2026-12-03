package com.nineseed.alchesay.tracker.workflow.step;

public interface StepListener {
    default void preStateChange(Step step, StepState newState, StepState oldState) {}
    default void postStateChange(Step step, StepState newState, StepState oldState) {}
}
