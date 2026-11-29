package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/** A panel wire: colour, cross-section, two endpoints and the user's bend points. */
public record Wire(
        String id,
        WireColour colour,
        CrossSection crossSection,
        Endpoint start,
        Endpoint end,
        List<Bend> bends) {

    public Wire {
        Objects.requireNonNull(id);
        Objects.requireNonNull(colour);
        Objects.requireNonNull(crossSection);
        Objects.requireNonNull(start);
        Objects.requireNonNull(end);
        bends = List.copyOf(bends);
    }
}
