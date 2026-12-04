package com.nineseed.alchesay.tracker.workflow;

public enum WorkflowState {
    READY,
    WAITING_FOR_FIRST_EVENT,
    IN_PROGRESS,
    COMPLETED,
    FAILED
}
