package com.nineseed.alchesay.tracker.rules;

import com.nineseed.alchesay.tracker.event.EventCache;
import com.nineseed.alchesay.tracker.workflow.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static com.nineseed.alchesay.tracker.rules.LogicalOperator.AND;
import static com.nineseed.alchesay.tracker.rules.LogicalOperator.OR;
import static org.assertj.core.api.Assertions.assertThat;

class LogicalRuleTest {

    private ObjectMapper mapper;
    private JsonNode rootNode;
    private Context oneContext;
    private Rule trueRule;
    private Rule falseRule;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper();
        rootNode = mapper.convertValue(Map.of("foo", "bar"), JsonNode.class);
        oneContext = new Context(new EventCache(Duration.ofMillis(200)));

        trueRule = (node, context) -> true;
        falseRule = (node, context) -> false;
    }

    @Test
    public void testOr() {
        Rule logicalRule = new LogicalRule(List.of(trueRule, falseRule), OR);
        assertThat(trueRule.test(rootNode, oneContext)).isTrue();
        assertThat(falseRule.test(rootNode, oneContext)).isFalse();
        assertThat(logicalRule.test(rootNode, oneContext)).isTrue();
        logicalRule = new LogicalRule(List.of(trueRule, trueRule), OR);
        assertThat(logicalRule.test(rootNode, oneContext)).isTrue();
        logicalRule  = new LogicalRule(List.of(falseRule, falseRule), OR);
        assertThat(logicalRule.test(rootNode, oneContext)).isFalse();
    }

    @Test
    public void testAnd() {
        Rule logicalRule = new LogicalRule(List.of(trueRule, falseRule), AND);
        assertThat(trueRule.test(rootNode, oneContext)).isTrue();
        assertThat(falseRule.test(rootNode, oneContext)).isFalse();
        assertThat(logicalRule.test(rootNode, oneContext)).isFalse();
        logicalRule = new LogicalRule(List.of(trueRule, trueRule), AND);
        assertThat(logicalRule.test(rootNode, oneContext)).isTrue();
        logicalRule  = new LogicalRule(List.of(falseRule, falseRule), AND);
        assertThat(logicalRule.test(rootNode, oneContext)).isFalse();
    }
}