package com.nineseed.alchesay.tracker.event;

import lombok.NonNull;
import tools.jackson.databind.JsonNode;

/**
 * An event, wrapping its JSON document. Two events are equal when their documents are equal, compared deeply
 * with {@link JsonNode#equals}.
 */
public record Event(JsonNode rootNode) {
    public Event(@NonNull JsonNode rootNode) {
        this.rootNode = rootNode;
    }
}
