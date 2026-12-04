package com.nineseed.alchesay.tracker.workflow.step;

import com.nineseed.alchesay.tracker.event.*;
import com.nineseed.alchesay.tracker.rules.MatchingRule;
import com.nineseed.alchesay.tracker.rules.Rule;
import com.nineseed.alchesay.tracker.workflow.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Collection;
import java.util.Map;

import static com.nineseed.alchesay.tracker.workflow.step.StepState.WAITING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

class WaitForEventStepTest {

    private Event event1;
    private Event event2;
    private Context context;
    private EventCache eventCache;
    private EventRegistrar eventRegistrar;

    @BeforeEach
    public void setup() {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode event1Node = mapper.convertValue(Map.of("event", Map.of("name", "foo_event", "id", "123456")), JsonNode.class);
        JsonNode event2Node = mapper.convertValue(Map.of("event", Map.of("name", "bar_event", "id", "098765")), JsonNode.class);

        event1 = new Event(event1Node);
        event2 = new Event(event2Node);
        eventCache = new EventCache(Duration.ofMillis(200));
        context = new Context(eventCache);
        eventRegistrar = new EventRegistrar(eventCache);
    }

    @Test
    void execute() {
        Rule eventRule = new MatchingRule(new ValueReference("eventName", "/event/name"),
                ValueComparison.EQUALS, "foo_event");
        WaitForEventStep step = new WaitForEventStep("wait for foo_event", eventRule, eventRegistrar);
        step.addValueReference(new ValueReference("id", "/event/id"));
        step.execute(context);
        assertThat(step.getState()).isEqualTo(WAITING);
        eventCache.put(event2);
        step.checkEvents();
        assertThat(step.getState()).isEqualTo(WAITING);
        assertThat(eventCache.getAll()).containsExactly(event2);
        eventCache.put(event1);
        step.checkEvents();
        assertThat(step.getState()).isEqualTo(StepState.COMPLETED);
        assertThat(eventCache.getAll()).containsExactly(event2);
        Collection<CapturedValue> values = context.getValues();
        assertThat(values).hasSize(1);
        CapturedValue capturedValue = values.iterator().next();
        assertThat(capturedValue.name()).isEqualTo("id");
        assertThat(capturedValue.value()).isEqualTo("123456");
    }

    @Test
    public void executeTwice()  {
        Rule eventRule = new MatchingRule(new ValueReference("eventName", "/event/name"),
                ValueComparison.EQUALS, "foo_event");
        WaitForEventStep step = new WaitForEventStep("wait for fooEvent", eventRule, eventRegistrar);
        step.addValueReference(new ValueReference("id", "/event/id"));
        step.execute(context);
        assertThat(step.getState()).isEqualTo(WAITING);
        eventCache.put(event1);
        step.checkEvents();
        assertThat(step.getState()).isEqualTo(StepState.COMPLETED);
        try {
            step.execute(context);
            fail("exception expected");
        } catch(IllegalStateException e) {
            assertThat(e.getMessage()).contains("step was previously completed");
        }
    }

    @Test
    public void eventsWontSlipThroughCracks()  {
        Rule eventRule = new MatchingRule(new ValueReference("eventName", "/event/name"),
                ValueComparison.EQUALS, "foo_event");
        WaitForEventStep step = new WaitForEventStep("wait for foo_event", eventRule, eventRegistrar, new WaitForEventStepListener() {
            @Override
            public void preCheckEvents(WaitForEventStep step) {
                WaitForEventStepListener.super.preCheckEvents(step);
                assertThat(eventCache.getAll()).containsExactly(event1);
            }

            @Override
            public void preRegisterForEvent(WaitForEventStep step, Rule rule) {
                WaitForEventStepListener.super.preRegisterForEvent(step, rule);
                // An event comes in just before we register
                eventRegistrar.handleEvent(event1);
            }
        });

        step.execute(context);
        assertThat(step.getState()).isEqualTo(StepState.COMPLETED);
    }

    @Test
    public void eventReceivedIsCalledFromRegistrar()  {
        Rule eventRule = new MatchingRule(new ValueReference("eventName", "/event/name"),
                ValueComparison.EQUALS, "foo_event");
        WaitForEventStep step = new WaitForEventStep("wait for foo_event", eventRule, eventRegistrar);
        step.execute(context);
        assertThat(step.getState()).isEqualTo(WAITING);
        eventRegistrar.handleEvent(event2);
        assertThat(step.getState()).isEqualTo(WAITING);
        assertThat(eventCache.getAll()).containsExactly(event2);
        eventRegistrar.handleEvent(event1);
        assertThat(step.getState()).isEqualTo(StepState.COMPLETED);
        assertThat(eventCache.getAll()).containsExactly(event2);
        // Somehow the step is called with  duplicate of the same event
        step.eventReceived(event1);
        assertThat(eventCache.getAll()).containsExactlyInAnyOrder(event1, event2);
    }

    @Test
    public void exceptionWhenCheckEventsBeforeExecute()  {
        Rule eventRule = new MatchingRule(new ValueReference("eventName", "/event/name"),
                ValueComparison.EQUALS, "foo_event");
        WaitForEventStep step = new WaitForEventStep("wait for foo_event", eventRule, eventRegistrar);
        step.addValueReference(new ValueReference("id", "/event/id"));
        try {
            step.checkEvents();
            fail("exception expected");
        } catch(IllegalStateException e) {
            assertThat(e.getMessage()).contains("checkEvents()");
        }
    }
}