package app.electrical.core.geometry;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The derived layout of a panel (never stored): every box and the sheet size.
 *
 * @param railsLeft  x of the rail start: rails, elements, rail blocks, busbars, both terminal rows and the output boxes
 *                   of the top/bottom bands
 * @param topRowY    y of the top terminal row band
 * @param bandTop    y of the top edge of the bottom cable band (also defined when that side is empty)
 * @param bottomRowY y of the bottom terminal row band
 */
public record Layout(
        int railsLeft,
        int topRowY,
        int railsTop,
        int railWidthModules,
        int bandTop,
        int bottomRowY,
        int width,
        int height,
        List<CableBox> cableBoxes,
        List<RailBox> rails,
        Map<String, ElementBox> elements,
        Map<String, BlockBox> blocks,
        Map<String, BusbarBox> busbars,
        Map<String, CableWireSpot> cableWires) {

    public Layout {
        cableBoxes = List.copyOf(cableBoxes);
        rails = List.copyOf(rails);
        elements = ordered(elements);
        blocks = ordered(blocks);
        busbars = ordered(busbars);
        cableWires = ordered(cableWires);
    }

    private static <V> Map<String, V> ordered(Map<String, V> map) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }
}
