package com.nineseed.alchesay.tracker.workflow;

import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.workflow.step.Step;
import com.nineseed.alchesay.tracker.workflow.step.StepListener;
import com.nineseed.alchesay.tracker.workflow.step.StepState;
import lombok.Getter;
import lombok.NonNull;

import java.util.List;

/**
 * A named sequence of {@link Step}s that registers for events through an {@link EventRegistrar}.
 */
@Getter
public class Workflow {
    private final String name;

    /** The steps, in order, as an unmodifiable copy of the list given at construction. */
    private final List<Step> steps;

    private final EventRegistrar eventRegistrar;

    /** The workflow's current state, {@link WorkflowState#READY} until it is started. */
    private volatile WorkflowState state = WorkflowState.READY;

    /** The context shared by all steps, created when the workflow starts. */
    private volatile Context context;

    /**
     * Creates a workflow.
     *
     * @param name      the workflow's name
     * @param steps     the steps, in order; copied, so later changes to this list don't affect the workflow
     * @param registrar the registrar the workflow's steps register for events with
     */
    public Workflow(@NonNull String name, @NonNull List<Step> steps, @NonNull EventRegistrar registrar) {
        this.name = name;
        this.steps = List.copyOf(steps);
        this.eventRegistrar = registrar;
    }

    /**
     * Starts the workflow by executing its first step with a new {@link Context}, and returns without waiting for
     * an event. The workflow is then {@link WorkflowState#WAITING_FOR_FIRST_EVENT}, or
     * {@link WorkflowState#COMPLETED} if it has no steps.
     * <p>
     * From then on, each time a step completes the next step is executed with the same context, on the thread that
     * completed the step. The workflow becomes {@link WorkflowState#IN_PROGRESS} once its first step is in progress
     * or completes, {@link WorkflowState#COMPLETED} when its last step completes, and {@link WorkflowState#FAILED}
     * if any step fails.
     * <p>
     * Steps must not block in {@link Step#execute}; a {@code WaitForEventStep} only registers for its event.
     *
     * @throws IllegalStateException if the workflow has already been started
     */
    public void start() {
        // Hold the lock only to claim the start; executing the first step outside it means a step completing on an
        // event thread never waits on this lock while holding its own.
        synchronized (this) {
            if (state != WorkflowState.READY) {
                throw new IllegalStateException("start() called, but workflow " + name + " is " + state);
            }
            if (steps.isEmpty()) {
                state = WorkflowState.COMPLETED;
                return;
            }
            context = new Context(eventRegistrar.getEventCache());
            for (int i = 0; i < steps.size(); i++) {
                steps.get(i).addStepListener(new WorkflowStepListener(i));
            }
            state = WorkflowState.WAITING_FOR_FIRST_EVENT;
        }
        // The first step may complete here, from a cached event, moving the workflow on before this returns
        steps.getFirst().execute(context);
    }

    /** Moves the workflow on as the step at {@code index} changes state. */
    private final class WorkflowStepListener implements StepListener {
        private final int index;

        private WorkflowStepListener(int index) {
            this.index = index;
        }

        @Override
        public void postStateChange(Step step, StepState newState, StepState oldState) {
            switch (newState) {
                case IN_PROGRESS -> state = WorkflowState.IN_PROGRESS;
                case FAILED -> state = WorkflowState.FAILED;
                case COMPLETED -> {
                    if (index == steps.size() - 1) {
                        state = WorkflowState.COMPLETED;
                    } else {
                        state = WorkflowState.IN_PROGRESS;
                        steps.get(index + 1).execute(context);
                    }
                }
                default -> { }
            }
        }
    }
}
