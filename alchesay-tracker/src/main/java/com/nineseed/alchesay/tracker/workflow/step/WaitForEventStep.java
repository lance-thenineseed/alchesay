package com.nineseed.alchesay.tracker.workflow.step;

import com.nineseed.alchesay.tracker.event.Event;
import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.event.EventRegistrarCallback;
import com.nineseed.alchesay.tracker.rules.Rule;
import com.nineseed.alchesay.tracker.workflow.Context;
import lombok.NonNull;

import java.util.Locale;

import static com.nineseed.alchesay.tracker.workflow.step.StepState.COMPLETED;
import static com.nineseed.alchesay.tracker.workflow.step.StepState.WAITING;

/**
 * A step that waits for an event matching a {@link Rule}.
 * <p>
 * {@link #execute} starts the step: it registers with the {@link EventRegistrar} for the next matching event,
 * then checks the context's cached events. Registering first means an event arriving in between is either
 * passed to the step or cached where the check finds it. {@link #checkEvents} checks the cache again.
 * <p>
 * Cached events are checked oldest first; the first matching event is removed from the cache, so no other step
 * can consume it. Once an event is consumed, either way, its values are captured, the step completes and its
 * registration is removed. A matching event delivered by the registrar after the step is done is put back in
 * the cache for other steps.
 */
public class WaitForEventStep extends BasicStep implements EventRegistrarCallback {
    private final Rule eventMatchRule;
    private volatile Context context;
    private final WaitForEventStepListener listener;
    private final EventRegistrar eventRegistrar;

    public WaitForEventStep(@NonNull String name, @NonNull Rule eventMatchRule, @NonNull EventRegistrar eventRegistrar) {
        this(name, eventMatchRule, eventRegistrar, new WaitForEventStepListener() {});
    }

    public WaitForEventStep(@NonNull String name, @NonNull Rule eventMatchRule, @NonNull EventRegistrar eventRegistrar, @NonNull WaitForEventStepListener listener) {
        super(name, listener);
        this.eventMatchRule = eventMatchRule;
        this.listener = listener;
        this.eventRegistrar = eventRegistrar;
    }

    /**
     * Starts waiting for a matching event, completing at once if one is already cached.
     *
     * @throws IllegalStateException if the step has already been executed
     */
    @Override
    public synchronized void execute(@NonNull Context context) {
        if (hasStarted()) {
            throw new IllegalStateException("execute() called, but step was previously "
                    + getState().name().toLowerCase(Locale.ROOT));
        }
        this.context = context;
        setState(WAITING);

        listener.preRegisterForEvent(this, eventMatchRule);
        eventRegistrar.registerForEvent(eventMatchRule, this, context);
        listener.postRegisterForEvent(this, eventMatchRule);

        checkEvents();
    }

    /**
     * Checks the context's cached events for one that matches the rule. Does nothing once the step is done.
     *
     * @throws IllegalStateException if the step has not been executed
     */
    public synchronized void checkEvents() {
        listener.preCheckEvents(this);
        try {
            if (context == null) {
                throw new IllegalStateException("checkEvents() called before execute()");
            }
            if (isDone()) {
                return;
            }
            for (Event event : context.getEventCache().getAll()) {
                // Only complete if this step removed the event; another step may have consumed it first
                if (eventMatchRule.test(event.rootNode(), context) && context.getEventCache().remove(event)) {
                    eventRegistrar.unregister(this);
                    complete(event);
                    return;
                }
            }
        } finally {
            listener.postCheckEvents(this);
        }
    }

    /**
     * Called by the registrar with a matching event. If the step is already done, having consumed a cached event
     * first, the event is put back in the cache for other steps.
     */
    @Override
    public synchronized void eventReceived(@NonNull Event event) {
        if (isDone()) {
            eventRegistrar.getEventCache().put(event);
            return;
        }
        complete(event);
    }

    private void complete(Event event) {
        capture(context, event.rootNode());
        setState(COMPLETED);
    }
}
