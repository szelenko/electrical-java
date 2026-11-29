package app.electrical.core.model;

import java.util.Objects;

/**
 * A busbar joining the inputs of consecutive devices of one rail: it covers the anchor
 * {@code firstElementId} and the next {@code count - 1} items.
 */
public record Busbar(
        String id,
        BusbarType type,
        ItemColour colour,
        String firstElementId,
        int count) {

    public Busbar {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(colour);
        Objects.requireNonNull(firstElementId);
    }
}
