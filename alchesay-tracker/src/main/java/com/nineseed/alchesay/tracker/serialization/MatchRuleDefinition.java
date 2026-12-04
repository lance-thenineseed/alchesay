package com.nineseed.alchesay.tracker.serialization;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nineseed.alchesay.tracker.event.ValueComparison;
import com.nineseed.alchesay.tracker.event.ValueReference;
import com.nineseed.alchesay.tracker.rules.MatchingRule;
import lombok.NonNull;

/**
 * The serialized form of a {@link MatchingRule}, e.g.
 * <pre>{@code
 * { "type": "match", "match": { "path": "/event/order_id", "value": "${orderId}", "comparison": "EQUALS" } }
 * }</pre>
 *
 * @param match what to capture and compare
 */
@JsonIgnoreProperties("type")
public record MatchRuleDefinition(@NonNull Match match) implements RuleDefinition {
    /** The JSON {@code "type"} of this rule. */
    public static final String TYPE = "match";

    @Override
    public MatchingRule toRule() {
        return new MatchingRule(new ValueReference(match.path(), match.path()), match.comparison(), match.value());
    }

    /**
     * The body of a match rule.
     *
     * @param path       the JSON Pointer path of the value to capture from the event
     * @param value      the value to compare against, which may contain {@code ${name}} placeholders; see
     *                   {@link MatchingRule}
     * @param comparison how to compare the captured value against {@code value}; {@code null} means
     *                   {@link ValueComparison#EQUALS}
     */
    public record Match(@NonNull String path, Object value, ValueComparison comparison) {
        public Match {
            comparison = comparison == null ? ValueComparison.EQUALS : comparison;
        }
    }
}
