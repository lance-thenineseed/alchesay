package com.nineseed.alchesay.tracker.workflow.step;

import com.nineseed.alchesay.tracker.event.CapturedValue;
import com.nineseed.alchesay.tracker.event.Event;
import com.nineseed.alchesay.tracker.event.EventCache;
import com.nineseed.alchesay.tracker.event.ValueReference;
import com.nineseed.alchesay.tracker.workflow.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.nineseed.alchesay.tracker.workflow.step.StepState.*;
import static org.assertj.core.api.Assertions.assertThat;

class BasicStepTest {

    private Event event5;
    private Event event4;
    private Event event1;
    private Event event2;
    private Event event3;
    private EventCache eventCache;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        eventCache = new EventCache(Duration.ofMillis(200));

        event1 = new Event(mapper.convertValue(Map.of("eventName", "order.created", "order_id", "1234"), JsonNode.class));
        event2 = new Event(mapper.convertValue(Map.of("eventName", "order.payment.initiated", "amount", 42.99), JsonNode.class));
        event3 = new Event(mapper.convertValue(Map.of("eventName", "order.payment.completed"), JsonNode.class));
        event4 = new Event(mapper.convertValue(Map.of("eventName", "order.inventory.reserved"), JsonNode.class));
        event5 = new Event(mapper.convertValue(Map.of("eventName", "order.completed", "order_id", "1234"), JsonNode.class));
    }

    @Test
    public void testExecuteAndCapture() {
        Context context = new Context(eventCache);
        BasicStep step = new BasicStep("basicStep") {
            @Override
            public void execute(Context context) {
                capture(context, event1.rootNode());
                setState(COMPLETED);
            }
        };

        step.addValueReference(new ValueReference("orderId", "/order_id"));
        step.execute(context);
        assertThat(step.getCapturedValues()).hasSize(1);
        Iterator<CapturedValue> iterator = step.getCapturedValues().iterator();
        CapturedValue capturedValue = iterator.next();
        assertThat(capturedValue.value()).isEqualTo("1234");
        assertThat(context.find("orderId").value()).isEqualTo("1234");
        assertThat(step.getState()).isEqualTo(COMPLETED);
        assertThat(step.isDone()).isTrue();
        assertThat(step.hasStarted()).isTrue();
    }

    @Test
    public void testWaiting() {
        Context context = new Context(eventCache);
        BasicStep step = new BasicStep("basicStep") {
            @Override
            public void execute(Context context) {
                setState(WAITING);
            }
        };

        step.execute(context);
        assertThat(step.getState()).isEqualTo(WAITING);
        assertThat(step.isDone()).isFalse();
        assertThat(step.hasStarted()).isTrue();
    }

    @Test
    public void testListener() {
        AtomicBoolean preCheckCalled = new AtomicBoolean(false);
        AtomicBoolean postCheckCalled = new AtomicBoolean(false);
        Context context = new Context(eventCache);
        BasicStep step = new BasicStep("basicTest", new StepListener() {
            @Override
            public void preStateChange(Step step, StepState newState, StepState oldState) {
                assertThat(newState).isEqualTo(COMPLETED);
                assertThat(oldState).isEqualTo(READY);
                assertThat(step.getState()).isEqualTo(READY);
                preCheckCalled.set(true);
            }

            @Override
            public void postStateChange(Step step, StepState newState, StepState oldState) {
                assertThat(newState).isEqualTo(COMPLETED);
                assertThat(oldState).isEqualTo(READY);
                assertThat(step.getState()).isEqualTo(COMPLETED);
                postCheckCalled.set(true);
            }
        }) {
            @Override
            public void execute(Context context) {
                setState(COMPLETED);
            }
        };
        step.execute(context);
        assertThat(step.getState()).isEqualTo(COMPLETED);
        assertThat(step.isDone()).isTrue();
        assertThat(preCheckCalled.get()).isTrue();
        assertThat(postCheckCalled.get()).isTrue();
    }

    @Test
    public void testAddListener() {
        AtomicBoolean preCheckCalled = new AtomicBoolean(false);
        AtomicBoolean postCheckCalled = new AtomicBoolean(false);
        Context context = new Context(eventCache);

        BasicStep step = new BasicStep("basicStep") {
            @Override
            public void execute(Context context) {
                setState(COMPLETED);
            }
        };

        StepListener stepListener = new StepListener() {
            @Override
            public void preStateChange(Step step, StepState newState, StepState oldState) {
                preCheckCalled.set(true);
            }

            @Override
            public void postStateChange(Step step, StepState newState, StepState oldState) {
                postCheckCalled.set(true);
            }
        };

        step.addStepListener(stepListener);
        step.execute(context);
        assertThat(step.getState()).isEqualTo(COMPLETED);
        assertThat(preCheckCalled.get()).isTrue();
        assertThat(postCheckCalled.get()).isTrue();
    }
}