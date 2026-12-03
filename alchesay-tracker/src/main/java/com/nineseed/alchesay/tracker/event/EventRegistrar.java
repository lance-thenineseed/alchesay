package com.nineseed.alchesay.tracker.event;

import com.nineseed.alchesay.tracker.rules.Rule;
import com.nineseed.alchesay.tracker.workflow.Context;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Notifies callbacks of events that match the rules they registered with.
 * <p>
 * Each event passed to {@link #handleEvent} is tested against every registered rule, in registration order,
 * using the {@link Context} given at registration to resolve {@code ${name}} placeholders. Registrations are
 * one-shot: the first matching event is passed to the callback, on the calling thread, and the registration
 * is removed. Even when several threads handle matching events at once, each callback is called only once.
 * <p>
 * If a callback throws an exception, it is logged and not rethrown, the remaining callbacks are still notified,
 * and the registration stays in place so a later matching event is passed to the callback again.
 * <p>
 * An event that no callback consumes is put in this registrar's {@link EventCache}, so steps can find events
 * that arrive before they register.
 * <p>
 * This class is thread-safe.
 */
@Slf4j
@Component
public class EventRegistrar {
    private final List<Registration> registrations = new CopyOnWriteArrayList<>();

    /** The cache that events no callback consumes are put in. */
    @Getter
    private final EventCache eventCache;

    /**
     * Creates a registrar.
     *
     * @param eventCache the cache to put events in that no callback consumes
     */
    public EventRegistrar(@NonNull EventCache eventCache) {
        this.eventCache = eventCache;
    }

    /** Compared by identity, so registering the same rule and callback twice gives two registrations. */
    private static final class Registration {
        private final Rule eventRule;
        private final EventRegistrarCallback callback;
        private final Context context;
        private final AtomicBoolean fired = new AtomicBoolean();

        private Registration(Rule eventRule, EventRegistrarCallback callback, Context context) {
            this.eventRule = eventRule;
            this.callback = callback;
            this.context = context;
        }
    }

    /**
     * Registers a callback for the next event that matches a rule.
     *
     * @param eventRule the rule an event must match
     * @param callback  the callback to notify of the first matching event
     * @param context   the context the rule is tested against
     */
    public void registerForEvent(@NonNull Rule eventRule, @NonNull EventRegistrarCallback callback,
                                 @NonNull Context context) {
        registrations.add(new Registration(eventRule, callback, context));
    }

    /**
     * Removes every registration of {@code callback} that has not fired. A callback already being notified on
     * another thread is not interrupted.
     *
     * @param callback the callback to unregister
     * @return {@code true} if a registration was removed
     */
    public boolean unregister(@NonNull EventRegistrarCallback callback) {
        return registrations.removeIf(registration -> registration.callback == callback);
    }

    /**
     * Notifies the callback of every registered rule that matches the event, removing each registration whose
     * callback returns normally. If no callback returns normally, the event is put in the event cache.
     *
     * @param event the event received
     */
    public void handleEvent(@NonNull Event event) {
        boolean consumed = false;
        for (Registration registration : registrations) {
            if (!registration.fired.get()
                    && registration.eventRule.test(event.rootNode(), registration.context)
                    // Only the thread that flips the flag fires, in case another thread matched it at the same time
                    && registration.fired.compareAndSet(false, true)) {
                try {
                    registration.callback.eventReceived(event);
                    registrations.remove(registration);
                    consumed = true;
                } catch (RuntimeException e) {
                    log.warn("Event callback failed; it will be retried on the next matching event", e);
                    registration.fired.set(false);
                }
            }
        }
        if (!consumed) {
            eventCache.put(event);
        }
    }
}
