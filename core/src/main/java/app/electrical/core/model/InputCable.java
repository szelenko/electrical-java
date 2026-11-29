package app.electrical.core.model;

import java.util.List;
import java.util.Objects;

/**
 * An input cable: every wire is a separate source potential. The rating is stored as fixed-scale integers
 * (voltage in tenths of a volt, frequency and cross-section in hundredths), never as floating point.
 */
public record InputCable(
        String id,
        String label,
        int voltageTenths,
        int frequencyHundredths,
        int crossSectionHundredths,
        List<CableWire> wires) {

    public InputCable {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        wires = List.copyOf(wires);
    }
}
