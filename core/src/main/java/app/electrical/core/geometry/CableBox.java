package app.electrical.core.geometry;

import app.electrical.core.model.CableSide;
import app.electrical.core.model.WireColour;
import java.util.List;

/**
 * A cable box with its wire points. Left/right boxes are {@code CABLE_BOX_H} wide and as tall as their wires need.
 *
 * @param index zero-based index within its own kind (the caption number is {@code index + 1})
 * @param line  cable line of its side: 0 is the outermost, wraps move boxes inwards
 */
public record CableBox(
        String id,
        CableKind kind,
        CableSide side,
        int index,
        int line,
        CableIcon icon,
        String label,
        int x,
        int y,
        int w,
        int h,
        List<WirePoint> wires) {

    /** A wire point of the box. */
    public record WirePoint(String id, WireColour colour, Pt pt) {
    }

    public CableBox {
        wires = List.copyOf(wires);
    }

    public boolean horizontal() {
        return side == CableSide.TOP || side == CableSide.BOTTOM;
    }
}
