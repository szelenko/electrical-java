package app.electrical.core.geometry;

import java.util.List;

/**
 * The read-only schematic of a panel as data: parts in draw order (bottom to top) and the bounds to show, in tenths of a
 * millimetre. Wires lie under the bodies of devices, blocks, busbars and cable boxes; contacts and feeds lie above.
 */
public record Drawing(Layout layout, Terminals.Bounds bounds, List<Part> parts) {

    public Drawing {
        parts = List.copyOf(parts);
    }
}
