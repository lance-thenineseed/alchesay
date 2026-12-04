package com.nineseed.alchesay.tracker.workflow;

import com.nineseed.alchesay.tracker.event.CapturedValue;
import com.nineseed.alchesay.tracker.event.Event;
import com.nineseed.alchesay.tracker.event.EventCache;
import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.serialization.WorkflowDefinitions;
import com.nineseed.alchesay.tracker.workflow.step.BasicStep;
import com.nineseed.alchesay.tracker.workflow.step.Step;
import com.nineseed.alchesay.tracker.workflow.step.StepState;
import lombok.AllArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowTest {

    private WorkflowDefinitions definitions;
    private EventRegistrar eventRegistrar;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() throws IOException {
        mapper = new ObjectMapper();
        try (InputStream in = WorkflowTest.class.getClassLoader().getResourceAsStream("WorkflowTest.json")) {
            definitions = mapper.readValue(in, WorkflowDefinitions.class);
        }
        EventCache eventCache = new EventCache(Duration.ofMillis(250));
        eventRegistrar = new EventRegistrar(eventCache);

    }

    @Test
    void construction() {
        List<Step> steps = new ArrayList<>();
        String name = "workflow1";
        EventCache eventCache = new EventCache(Duration.ofMillis(200));
        EventRegistrar registrar = new EventRegistrar(eventCache);
        Workflow workflow = new Workflow(name, steps, registrar);
        assertThat(workflow).isNotNull();
        assertThat(workflow.getEventRegistrar()).isEqualTo(registrar);
        assertThat(workflow.getSteps()).isEmpty();
        assertThat(workflow.getName()).isEqualTo(name);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.READY);
    }

    @Test
    void start() {
        Workflow workflow = definitions.toWorkflow("customer_order", eventRegistrar);
        workflow.start();
        assertThat(workflow.getState()).isEqualTo(WorkflowState.WAITING_FOR_FIRST_EVENT);
    }

    @Test
    public void stateTransitionsToComplete() {
        Workflow workflow = definitions.toWorkflow("customer_order", eventRegistrar);
        workflow.start();
        assertThat(workflow.getState()).isEqualTo(WorkflowState.WAITING_FOR_FIRST_EVENT);
        String orderId = "1234";
        Event newOrderEvent = newEvent("new_customer_order", orderId);
        eventRegistrar.handleEvent(newOrderEvent);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.IN_PROGRESS);
        Event paymentEvent = newEvent("payment_received", orderId);
        eventRegistrar.handleEvent(paymentEvent);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.IN_PROGRESS);
        Event inventoryEvent = newEvent("inventory_packaged", orderId);
        eventRegistrar.handleEvent(inventoryEvent);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.IN_PROGRESS);
        Event shippingEvent = newEvent("shipment_sent", orderId);
        eventRegistrar.handleEvent(shippingEvent);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.IN_PROGRESS);
        Event deliveryEvent = newEvent("package_delivered",  orderId);
        eventRegistrar.handleEvent(deliveryEvent);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.COMPLETED);
        Map<String, CapturedValue> valueMap = workflow.getContext().getValuesAsMap();
        assertThat(valueMap).isNotEmpty();
        CapturedValue orderIdValue = valueMap.get("orderId");
        assertThat(orderIdValue).isNotNull();
        assertThat(orderIdValue.value()).isEqualTo(orderId);
    }

    @Test
    public void valuesCaptured() {
        Workflow workflow = definitions.toWorkflow("customer_order", eventRegistrar);
        String orderId = "123-456-789";
        String originLocation = "Enid, OK";
        String destinationLocation = "Chicago, IL";
        String shippingDate = "2026-11-30";
        String arrivalDateEstimate = "2026-12-04";
        String arrivalDateActual = "2026-12-05";
        Double paymentAmount = 45.72;
        workflow.start();
        Event newOrderEvent = newEvent("new_customer_order", orderId);
        eventRegistrar.handleEvent(newOrderEvent);
        Event paymentEvent = newEvent("payment_received", orderId, List.of(
                new NameValue("amount", paymentAmount)
        ));
        eventRegistrar.handleEvent(paymentEvent);
        Event inventoryEvent = newEvent("inventory_packaged", orderId, List.of(
                new NameValue("distribution_center_location", originLocation)
        ));
        eventRegistrar.handleEvent(inventoryEvent);
        Event shippingEvent = newEvent("shipment_sent", orderId,  List.of(
                new NameValue("date_sent", shippingDate),
                new NameValue("date_delivery_expected", arrivalDateEstimate),
                new NameValue("destination_location", destinationLocation)
        ));
        eventRegistrar.handleEvent(shippingEvent);
        Event deliveryEvent = newEvent("package_delivered",  orderId,  List.of(
                new NameValue("date", arrivalDateActual)
        ));
        eventRegistrar.handleEvent(deliveryEvent);
        assertThat(workflow.getState()).isEqualTo(WorkflowState.COMPLETED);
        Map<String, CapturedValue> valueMap = workflow.getContext().getValuesAsMap();
        assertThat(valueMap.get("orderId").value()).isEqualTo(orderId);
        assertThat(valueMap.get("paymentAmount").value()).isEqualTo(paymentAmount);
        assertThat(valueMap.get("originLocation").value()).isEqualTo(originLocation);
        assertThat(valueMap.get("destinationLocation").value()).isEqualTo(destinationLocation);
        assertThat(valueMap.get("shippingDate").value()).isEqualTo(shippingDate);
        assertThat(valueMap.get("arrivalDateEstimate").value()).isEqualTo(arrivalDateEstimate);
        assertThat(valueMap.get("arrivalDateActual").value()).isEqualTo(arrivalDateActual);
    }

    @Test
    public void emptySteps() {
        Workflow workflow = new Workflow("workflow1", List.of(), eventRegistrar);
        workflow.start();
        assertThat(workflow.getState()).isEqualTo(WorkflowState.COMPLETED);
    }

    @Test
    public void cantCallStartTwice() {
        Workflow workflow = definitions.toWorkflow("customer_order", eventRegistrar);
        workflow.start();
        assertThatThrownBy(workflow::start).isInstanceOf(IllegalStateException.class);
    }

    @Test
    public void failedStepMakesWorkflowFail() {
        Workflow workflow = new Workflow("workflow1", List.of(
                new BasicStep("joe") {
                    @Override
                    public void execute(Context context) {
                        setState(StepState.FAILED);
                    }
                }
        ), eventRegistrar);
        workflow.start();
        assertThat(workflow.getState()).isEqualTo(WorkflowState.FAILED);
    }

    @Test
    public void inProgressStepMakesWorkflowInProgress() {
        Workflow workflow = new Workflow("workflow1", List.of(
                new BasicStep("mary") {
                    @Override
                    public void execute(Context context) {
                        setState(StepState.IN_PROGRESS);
                    }
                }
        ), eventRegistrar);
        workflow.start();
        assertThat(workflow.getState()).isEqualTo(WorkflowState.IN_PROGRESS);
    }

    @AllArgsConstructor
    private static class NameValue {
        private String name;
        private Object value;
    }

    private Event newEvent(String eventName, String orderId) {
        return newEvent(eventName, orderId, List.of());
    }

    private Event newEvent(String eventName, String orderId, List<NameValue> values) {
        Map<String, Object> eventMap = new LinkedHashMap<>();
        Map<String, Object> valueMap = new LinkedHashMap<>();
        eventMap.put("event", valueMap);
        valueMap.put("order_id", orderId);
        valueMap.put("name", eventName);
        values.forEach(value -> valueMap.put(value.name, value.value));
        return new Event(mapper.convertValue(eventMap, JsonNode.class));
    }
}