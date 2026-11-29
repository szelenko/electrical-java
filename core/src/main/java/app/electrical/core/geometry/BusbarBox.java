package app.electrical.core.geometry;

import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ItemColour;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A busbar body and its feeds.
 *
 * @param swapped      the anchor's input edge is the bottom one
 * @param feeds        feed points by role (0 = L/L1, 1 = N, 2 = L2, 3 = L3) on the outer long edge, in drawing order
 * @param poleLabels   {@code L3} / {@code L3N} only: the phase text at every covered pole input
 * @param dir          direction a wire leaves a feed
 * @param coveredCount covered items including the anchor, clamped to the items the rail has
 */
public record BusbarBox(
        String id,
        String railId,
        int railIndex,
        BusbarType type,
        ItemColour colour,
        int x,
        int y,
        int w,
        int h,
        boolean swapped,
        Map<Integer, Pt> feeds,
        List<PoleLabel> poleLabels,
        Direction dir,
        int coveredCount) {

    /** Phase text and its x position. */
    public record PoleLabel(int x, String text) {
    }

    public BusbarBox {
        feeds = Collections.unmodifiableMap(new LinkedHashMap<>(feeds));
        poleLabels = List.copyOf(poleLabels);
    }
}
