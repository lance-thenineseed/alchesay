package com.nineseed.alchesay.tracker.event;

import lombok.Getter;
import lombok.NonNull;
import tools.jackson.databind.JsonNode;

@Getter
public class Event {
    JsonNode rootNode;

    public Event(@NonNull JsonNode rootNode) {
        this.rootNode = rootNode;
    }
}
