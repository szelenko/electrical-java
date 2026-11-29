package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/** An output cable (lighting or sockets). */
public record OutputCable(
        String id,
        String label,
        String description,
        OutputLoad load,
        List<CableWire> wires) {

    public OutputCable {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
        Objects.requireNonNull(load);
        wires = List.copyOf(wires);
    }
}
