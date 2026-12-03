package com.nineseed.alchesay.tracker.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventCacheTest {

    private Event fooEvent;
    private ObjectMapper mapper;
    private Event barEvent;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper();
        fooEvent = new Event(mapper.convertValue(Map.of("eventName", "foo"), JsonNode.class));
        barEvent = new Event(mapper.convertValue(Map.of("eventName", "bar"), JsonNode.class));
    }

    @Test
    public void testBasicCache() {
        EventCache eventCache = new EventCache(Duration.ofMinutes(5));
        eventCache.put(fooEvent);
        List<Event> events = eventCache.getAll();
        assertThat(events).isNotNull();
        assertThat(events).hasSize(1);
        assertThat(events.getFirst()).isEqualTo(fooEvent);
        eventCache.put(barEvent);
        events = eventCache.getAll();
        assertThat(events).isNotNull();
        assertThat(events).hasSize(2);
        assertThat(events).containsExactly(fooEvent, barEvent);
        eventCache.remove(fooEvent);
        assertThat(eventCache.getAll()).containsExactly(barEvent);
        eventCache.clear();
        assertThat(eventCache.getAll()).isNotNull();
        assertThat(eventCache.getAll()).isEmpty();
    }

    @Test
    public void testTimeout() {
        AtomicLong now = new AtomicLong();
        EventCache eventCache = new EventCache(Duration.ofMinutes(5), now::get);
        eventCache.put(fooEvent);
        now.addAndGet(Duration.ofMinutes(5).toNanos() - 1);
        assertThat(eventCache.getAll()).containsExactly(fooEvent);
        now.incrementAndGet();
        assertThat(eventCache.getAll()).isEmpty();
    }

    @Test
    public void testBadParameter() {
        assertThatThrownBy(() -> new EventCache(Duration.ofMinutes(5).negated()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EventCache(Duration.ofMinutes(0)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}