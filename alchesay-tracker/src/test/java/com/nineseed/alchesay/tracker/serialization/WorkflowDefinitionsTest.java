package com.nineseed.alchesay.tracker.serialization;

import com.nineseed.alchesay.tracker.event.Event;
import com.nineseed.alchesay.tracker.event.EventCache;
import com.nineseed.alchesay.tracker.event.EventRegistrar;
import com.nineseed.alchesay.tracker.event.ValueComparison;
import com.nineseed.alchesay.tracker.rules.LogicalOperator;
import com.nineseed.alchesay.tracker.workflow.Context;
import com.nineseed.alchesay.tracker.workflow.Workflow;
import com.nineseed.alchesay.tracker.workflow.step.Step;
import com.nineseed.alchesay.tracker.workflow.step.StepState;
import com.nineseed.alchesay.tracker.workflow.step.WaitForEventStep;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkflowDefinitionsTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private EventCache eventCache;
    private EventRegistrar registrar;
    private Context context;

    @BeforeEach
    void setUp() {
        eventCache = new EventCache(Duration.ofSeconds(10));
        registrar = new EventRegistrar(eventCache);
        context = new Context(eventCache);
    }

    private WorkflowDefinitions loadTestFile() throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("WorkflowTest.json")) {
            assertThat(in).as("WorkflowTest.json on the test classpath").isNotNull();
            return mapper.readValue(in, WorkflowDefinitions.class);
        }
    }

    private WorkflowDefinitions read(String json) {
        return mapper.readValue(json, WorkflowDefinitions.class);
    }

    private Event event(String name, Object orderId) {
        return new Event(mapper.valueToTree(Map.of("event", Map.of("name", name, "order_id", orderId))));
    }

    @Test
    void readsTestFile() throws IOException {
        WorkflowDefinitions definitions = loadTestFile();

        assertThat(definitions.workflows()).containsExactly(new WorkflowDefinition("customer_order",
                List.of("new_customer_order", "payment_received", "inventory_packaged", "shipment_sent",
                        "package_delivered")));
        assertThat(definitions.steps()).hasSize(5).allMatch(step -> step instanceof WaitForEventStepDefinition);

        WaitForEventStepDefinition first = (WaitForEventStepDefinition) definitions.steps().getFirst();
        assertThat(first.name()).isEqualTo("new_customer_order");
        assertThat(first.rule()).isEqualTo(new MatchRuleDefinition(
                new MatchRuleDefinition.Match("/event/name", "new_customer_order", ValueComparison.EQUALS)));
        assertThat(first.values()).containsExactly(new ValueDefinition("orderId", "/event/order_id"));

        WaitForEventStepDefinition second = (WaitForEventStepDefinition) definitions.steps().get(1);
        assertThat(second.values()).containsExactly(new ValueDefinition("paymentAmount", "/event/amount"));
        assertThat(second.rule()).isInstanceOfSatisfying(LogicalRuleDefinition.class, rule -> {
            assertThat(rule.type()).isEqualTo(LogicalOperator.AND);
            assertThat(rule.rules()).containsExactly(
                    new MatchRuleDefinition(new MatchRuleDefinition.Match("/event/name", "payment_received", null)),
                    new MatchRuleDefinition(new MatchRuleDefinition.Match("/event/order_id", "${orderId}", null)));
        });
    }

    @Test
    void toWorkflowBuildsStepsInOrder() throws IOException {
        Workflow workflow = loadTestFile().toWorkflow("customer_order", registrar);

        assertThat(workflow.getName()).isEqualTo("customer_order");
        assertThat(workflow.getEventRegistrar()).isSameAs(registrar);
        assertThat(workflow.getSteps())
                .allMatch(step -> step instanceof WaitForEventStep)
                .allMatch(step -> step.getState() == StepState.READY)
                .extracting(Step::getName)
                .containsExactly("new_customer_order", "payment_received", "inventory_packaged", "shipment_sent",
                        "package_delivered");
    }

    @Test
    void builtStepsMatchEventsAndCaptureValues() throws IOException {
        List<Step> steps = loadTestFile().toWorkflow("customer_order", registrar).getSteps();
        Step newOrder = steps.get(0);
        Step paymentReceived = steps.get(1);

        newOrder.execute(context);
        registrar.handleEvent(event("new_customer_order", 42));
        assertThat(newOrder.getState()).isEqualTo(StepState.COMPLETED);
        assertThat(context.find("orderId").value()).isEqualTo(42);

        paymentReceived.execute(context);
        registrar.handleEvent(event("payment_received", 7));
        assertThat(paymentReceived.getState()).as("payment for another order").isEqualTo(StepState.WAITING);
        registrar.handleEvent(event("payment_received", 42));
        assertThat(paymentReceived.getState()).isEqualTo(StepState.COMPLETED);
    }

    @Test
    void eachWorkflowGetsNewSteps() throws IOException {
        WorkflowDefinitions definitions = loadTestFile();
        Workflow first = definitions.toWorkflow("customer_order", registrar);
        Workflow second = definitions.toWorkflow("customer_order", registrar);

        for (int i = 0; i < first.getSteps().size(); i++) {
            assertThat(second.getSteps().get(i)).isNotSameAs(first.getSteps().get(i));
        }
        assertThat(definitions.toWorkflows(registrar)).hasSize(1)
                .allSatisfy(workflow -> assertThat(workflow.getSteps().getFirst())
                        .isNotSameAs(first.getSteps().getFirst()));
    }

    @Test
    void stepsCanBeSharedBetweenWorkflows() {
        WorkflowDefinitions definitions = read("""
                {
                  "workflows": [
                    { "name": "one", "steps": ["a", "b"] },
                    { "name": "two", "steps": ["b"] }
                  ],
                  "steps": [
                    { "type": "waitForEvent", "name": "a", "rule": { "type": "match", "match": { "path": "/a", "value": 1 } } },
                    { "name": "b", "rule": { "type": "match", "match": { "path": "/b", "value": 2 } } }
                  ]
                }
                """);

        List<Workflow> workflows = definitions.toWorkflows(registrar);

        assertThat(workflows).extracting(Workflow::getName).containsExactly("one", "two");
        assertThat(workflows.get(0).getSteps()).extracting(Step::getName).containsExactly("a", "b");
        assertThat(workflows.get(1).getSteps()).extracting(Step::getName).containsExactly("b");
    }

    @Test
    void matchUsesGivenComparison() {
        WorkflowDefinitions definitions = read("""
                {
                  "workflows": [ { "name": "w", "steps": ["big_order"] } ],
                  "steps": [ {
                    "name": "big_order",
                    "rule": { "type": "match", "match": { "path": "/event/order_id", "value": 100, "comparison": "GREATER_THAN" } }
                  } ]
                }
                """);
        Step step = definitions.toWorkflow("w", registrar).getSteps().getFirst();

        step.execute(context);
        registrar.handleEvent(event("order", 100));
        assertThat(step.getState()).isEqualTo(StepState.WAITING);
        registrar.handleEvent(event("order", 101));
        assertThat(step.getState()).isEqualTo(StepState.COMPLETED);
    }

    @Test
    void orRule() {
        WorkflowDefinitions definitions = read("""
                {
                  "workflows": [ { "name": "w", "steps": ["either"] } ],
                  "steps": [ {
                    "name": "either",
                    "rule": { "type": "OR", "rules": [
                      { "type": "match", "match": { "path": "/event/name", "value": "cancelled" } },
                      { "type": "match", "match": { "path": "/event/name", "value": "refunded" } }
                    ] }
                  } ]
                }
                """);
        Step step = definitions.toWorkflow("w", registrar).getSteps().getFirst();

        step.execute(context);
        registrar.handleEvent(event("shipped", 1));
        assertThat(step.getState()).isEqualTo(StepState.WAITING);
        registrar.handleEvent(event("refunded", 1));
        assertThat(step.getState()).isEqualTo(StepState.COMPLETED);
    }

    @Test
    void missingSectionsAreEmpty() {
        WorkflowDefinitions definitions = read("{}");

        assertThat(definitions.workflows()).isEmpty();
        assertThat(definitions.steps()).isEmpty();
        assertThat(definitions.toWorkflows(registrar)).isEmpty();
    }

    @Test
    void undefinedStepIsRejected() {
        assertThatThrownBy(() -> read("""
                { "workflows": [ { "name": "w", "steps": ["nope"] } ], "steps": [] }
                """))
                .isInstanceOf(DatabindException.class)
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .hasRootCauseMessage("Workflow w refers to undefined step: nope");
    }

    @Test
    void duplicateStepNameIsRejected() {
        assertThatThrownBy(() -> read("""
                { "steps": [
                  { "name": "a", "rule": { "type": "match", "match": { "path": "/a", "value": 1 } } },
                  { "name": "a", "rule": { "type": "match", "match": { "path": "/a", "value": 2 } } }
                ] }
                """))
                .isInstanceOf(DatabindException.class)
                .hasRootCauseMessage("Duplicate step name: a");
    }

    @Test
    void duplicateWorkflowNameIsRejected() {
        assertThatThrownBy(() -> read("""
                { "workflows": [ { "name": "w", "steps": [] }, { "name": "w", "steps": [] } ] }
                """))
                .isInstanceOf(DatabindException.class)
                .hasRootCauseMessage("Duplicate workflow name: w");
    }

    @Test
    void unknownRuleTypeIsRejected() {
        assertThatThrownBy(() -> read("""
                { "steps": [ { "name": "a", "rule": { "type": "XOR", "rules": [] } } ] }
                """))
                .isInstanceOf(DatabindException.class)
                .hasMessageContaining("XOR");
    }

    @Test
    void ruleWithoutTypeIsRejected() {
        assertThatThrownBy(() -> read("""
                { "steps": [ { "name": "a", "rule": { "match": { "path": "/a", "value": 1 } } } ] }
                """))
                .isInstanceOf(DatabindException.class)
                .hasMessageContaining("type");
    }

    @Test
    void stepWithoutRuleIsRejected() {
        assertThatThrownBy(() -> read("""
                { "steps": [ { "name": "a" } ] }
                """))
                .isInstanceOf(DatabindException.class)
                .hasRootCauseInstanceOf(NullPointerException.class);
    }

    @Test
    void unknownWorkflowNameIsRejected() throws IOException {
        WorkflowDefinitions definitions = loadTestFile();

        assertThatThrownBy(() -> definitions.toWorkflow("nope", registrar))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No workflow named: nope");
    }
}
