package com.nineseed.alchesay.tracker.serialization;

import com.nineseed.alchesay.tracker.event.ValueReference;
import lombok.NonNull;

/**
 * The serialized form of a {@link ValueReference}, e.g. {@code { "name": "orderId", "path": "/event/order_id" }}.
 *
 * @param name the name given to captured values
 * @param path the JSON Pointer path of the value
 */
public record ValueDefinition(@NonNull String name, @NonNull String path) {
    /**
     * @return a value reference for this definition
     * @throws IllegalArgumentException if {@code path} is not a valid JSON Pointer
     */
    public ValueReference toValueReference() {
        return new ValueReference(name, path);
    }
}
