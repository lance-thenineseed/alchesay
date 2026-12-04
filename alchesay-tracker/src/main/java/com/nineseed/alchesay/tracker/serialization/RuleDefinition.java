package com.nineseed.alchesay.tracker.serialization;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.nineseed.alchesay.tracker.rules.Rule;

/**
 * The serialized form of a {@link Rule}.
 * <p>
 * The JSON {@code "type"} property picks the implementation and is required. It stays visible to the
 * implementation, so one record can serve several types, as {@link LogicalRuleDefinition} does for
 * {@code "AND"} and {@code "OR"}. To add a rule type, add a record implementing this interface and list it in
 * {@link JsonSubTypes} below.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type", visible = true)
@JsonSubTypes({
        @JsonSubTypes.Type(value = MatchRuleDefinition.class, name = MatchRuleDefinition.TYPE),
        @JsonSubTypes.Type(value = LogicalRuleDefinition.class, names = {"AND", "OR"})
})
public interface RuleDefinition {
    /**
     * @return a new rule for this definition
     */
    Rule toRule();
}
