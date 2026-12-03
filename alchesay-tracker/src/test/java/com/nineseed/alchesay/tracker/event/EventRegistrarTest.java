package com.nineseed.alchesay.tracker.event;

import com.nineseed.alchesay.tracker.rules.LogicalOperator;
import com.nineseed.alchesay.tracker.rules.LogicalRule;
import com.nineseed.alchesay.tracker.rules.MatchingRule;
import com.nineseed.alchesay.tracker.rules.Rule;
import com.nineseed.alchesay.tracker.workflow.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static com.nineseed.alchesay.tracker.event.ValueComparison.EQUALS;
import static org.assertj.core.api.Assertions.assertThat;

class EventRegistrarTest {
    private final static String EVENT_ID = "78-ght-zs1";
    private final static String EVENT_ID_2 = "some-other-id";
    private Rule fooEventRule;
    private Event fooEvent;
    private Event barEvent;
    private EventRegistrar registrar;
    private EventRegistrarCallbackImpl callback;
    private Context context;
    private Event fooEvent2;
    private ObjectMapper mapper;
    private EventCache eventCache;

    @BeforeEach
    void setUp() {
        eventCache = new EventCache(Duration.ofMillis(250));
        mapper = new ObjectMapper();
        context = new Context(eventCache);
        fooEventRule = new MatchingRule(new ValueReference("eventName","/eventName"), EQUALS, "fooEvent");
        fooEvent = new Event(mapper.convertValue(Map.of("eventName", "fooEvent", "id", EVENT_ID), JsonNode.class));
        barEvent = new Event(mapper.convertValue(Map.of("eventName", "barEvent", "id", EVENT_ID_2), JsonNode.class));
        fooEvent2 = new Event(mapper.convertValue(Map.of("eventName", "fooEvent", "id", EVENT_ID_2), JsonNode.class));
        assertThat(fooEvent).isNotEqualTo(fooEvent2);
        registrar = new EventRegistrar(eventCache);
        callback = new EventRegistrarCallbackImpl();
    }

    @Test
    void construction() {
        assertThat(registrar).isNotNull();
        assertThat(registrar.getEventCache()).isSameAs(eventCache);
    }

    @Test
    void eventReceived() {
        registrar.registerForEvent(fooEventRule, callback, context);
        registrar.handleEvent(fooEvent);
        assertThat(callback.capturedId.value()).isEqualTo(EVENT_ID);
    }

    @Test
    void eventReceivedWithWrongEvent() {
        registrar.registerForEvent(fooEventRule, callback, context);
        registrar.handleEvent(barEvent);
        assertThat(callback.capturedId).isNull();
        assertThat(eventCache.getAll()).containsExactly(barEvent);
    }

    @Test
    void eventReceivedOnlyOnce() {
        registrar.registerForEvent(fooEventRule, callback, context);
        registrar.handleEvent(fooEvent);
        registrar.handleEvent(fooEvent2);
        assertThat(callback.capturedId.value()).isEqualTo(EVENT_ID);
        assertThat(eventCache.getAll()).containsExactly(fooEvent2);
    }

    @Test
    void contextPassedThrough() {
        context.putValue(new CapturedValue("otherId", EVENT_ID));
        Rule barEventRule = new LogicalRule(List.of(
                new MatchingRule(new ValueReference("eventName", "/eventName"), EQUALS, "barEvent"),
                new MatchingRule(new ValueReference("id", "/id"), EQUALS, "${otherId}")),
                LogicalOperator.AND);
        Event barEvent2 = new Event(mapper.convertValue(Map.of("eventName", "barEvent", "id", EVENT_ID), JsonNode.class));

        registrar.registerForEvent(barEventRule, callback, context);
        registrar.handleEvent(barEvent);
        registrar.handleEvent(barEvent2);
        assertThat(callback.capturedId.value()).isEqualTo(EVENT_ID);
    }

    @Test
    public void eventNotCachedThroughContext() {
        EventCache alternateEventCache = new EventCache(Duration.ofMillis(200));
        context = new Context(alternateEventCache);
        registrar.registerForEvent(fooEventRule, callback, context);
        registrar.handleEvent(barEvent);
        assertThat(eventCache.getAll()).containsExactly(barEvent);
        assertThat(alternateEventCache.getAll()).isEmpty();
    }

    @Test
    void exceptionInCallback() {
        callback.throwException = true;
        registrar.registerForEvent(fooEventRule, callback, context);
        registrar.handleEvent(fooEvent);
        assertThat(callback.capturedId).isNull();
        callback.throwException = false;
        registrar.handleEvent(fooEvent);
        assertThat(callback.capturedId.value()).isEqualTo(EVENT_ID);
    }

    public static class EventRegistrarCallbackImpl implements EventRegistrarCallback {
        private CapturedValue capturedId;
        private boolean throwException = false;

        @Override
        public void eventReceived(Event event) {
            if(throwException) {
                throw new RuntimeException("test");
            }
            ValueReference ref = new ValueReference("id", "/id");
            capturedId = ref.capture(event.rootNode());
        }
    }
}