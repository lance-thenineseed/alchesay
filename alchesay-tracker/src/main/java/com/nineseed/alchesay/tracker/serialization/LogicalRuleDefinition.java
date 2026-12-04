package com.nineseed.alchesay.tracker.serialization;

import com.nineseed.alchesay.tracker.rules.LogicalOperator;
import com.nineseed.alchesay.tracker.rules.LogicalRule;
import lombok.NonNull;

import java.util.List;

/**
 * The serialized form of a {@link LogicalRule}, e.g.
 * <pre>{@code
 * { "type": "AND", "rules": [ { "type": "match", ... }, { "type": "match", ... } ] }
 * }</pre>
 *
 * @param type  the operator combining the rules, which is also the JSON {@code "type"}
 * @param rules the rules to combine, in evaluation order
 */
public record LogicalRuleDefinition(@NonNull LogicalOperator type, @NonNull List<RuleDefinition> rules)
        implements RuleDefinition {

    public LogicalRuleDefinition {
        rules = List.copyOf(rules);
    }

    /**
     * @throws IllegalArgumentException if {@code rules} is empty
     */
    @Override
    public LogicalRule toRule() {
        return new LogicalRule(rules.stream().map(RuleDefinition::toRule).toList(), type);
    }
}
