package com.nineseed.alchesay.tracker.event;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EventTest {

    @Test
    void testEquality() {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode node1 = mapper.convertValue(Map.of("foo", "bar"), JsonNode.class);
        JsonNode node2 = mapper.convertValue(Map.of("foo", "bar"), JsonNode.class);
        Event event1 = new Event(node1);
        Event event2 = new Event(node2);

        assertEquals(event1, event2);
    }
}