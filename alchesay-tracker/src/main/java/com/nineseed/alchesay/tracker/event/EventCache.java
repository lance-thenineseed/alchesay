package com.nineseed.alchesay.tracker.event;

import lombok.NonNull;

import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.LongSupplier;

/**
 * A cache of Event objects that holds onto objects for a configurable amount of time.
 * This class is thread-safe
 * <p>
 * Each event expires {@code timeout} after it is put. Expired events are removed whenever the cache is
 * accessed; there is no background thread.
 */
public class EventCache {
    private final long timeoutNanos;
    private final LongSupplier nanoTime;
    /** Entries in the order they were put, which is also (nearly) the order they expire. */
    private final Queue<Entry> entries = new ConcurrentLinkedQueue<>();

    private record Entry(Event event, long expiresAtNanos) {
    }

    /**
     * Creates an event cache.
     *
     * @param timeout how long each event is held after it is put
     * @throws IllegalArgumentException if {@code timeout} is zero or negative
     */
    public EventCache(@NonNull Duration timeout) {
        this(timeout, System::nanoTime);
    }

    /**
     * Creates an event cache with its own time source, so tests can control when events expire. Production
     * code should use {@link #EventCache(Duration)}.
     *
     * @param timeout  how long each event is held after it is put
     * @param nanoTime the current time in nanoseconds, with the same meaning as {@link System#nanoTime()}
     * @throws IllegalArgumentException if {@code timeout} is zero or negative
     */
    public EventCache(@NonNull Duration timeout, @NonNull LongSupplier nanoTime) {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive: " + timeout);
        }
        this.timeoutNanos = timeout.toNanos();
        this.nanoTime = nanoTime;
    }

    /**
     * Adds an event to the cache.
     *
     * @param event the event to add
     */
    public void put(@NonNull Event event) {
        long now = nanoTime.getAsLong();
        removeExpired(now);
        entries.add(new Entry(event, now + timeoutNanos));
    }

    /**
     * @return a snapshot of the unexpired events, in the order they were put
     */
    public List<Event> getAll() {
        long now = nanoTime.getAsLong();
        removeExpired(now);
        return entries.stream()
                .filter(entry -> !isExpired(entry, now))
                .map(Entry::event)
                .toList();
    }

    /**
     * Removes an event from the cache. If the event was put more than once, every copy is removed.
     * Events are matched with {@link Object#equals}.
     *
     * @param event the event to remove
     * @return {@code true} if the cache held the event
     */
    public boolean remove(@NonNull Event event) {
        return entries.removeIf(entry -> entry.event().equals(event));
    }

    /**
     * Removes every event from the cache. Events put by other threads while this runs may or may not be removed.
     */
    public void clear() {
        entries.clear();
    }

    /**
     * Removes expired entries from the head of the queue. Concurrent puts can leave an entry slightly out of
     * expiry order, so an expired entry may briefly remain behind an unexpired one; {@link #getAll} filters
     * those out.
     */
    private void removeExpired(long now) {
        Entry head;
        while ((head = entries.peek()) != null && isExpired(head, now)) {
            entries.remove(head);
        }
    }

    private static boolean isExpired(Entry entry, long now) {
        // Subtract rather than compare directly, since System.nanoTime() may overflow
        return now - entry.expiresAtNanos() >= 0;
    }
}
