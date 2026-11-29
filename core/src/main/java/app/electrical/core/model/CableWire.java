package app.electrical.core.model;

import java.util.Objects;

/** A wire of a cable; a connection point that panel wires attach to. */
public record CableWire(String id, WireColour colour) {

    public CableWire {
        Objects.requireNonNull(id);
        Objects.requireNonNull(colour);
    }
}
