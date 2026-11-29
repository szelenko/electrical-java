package app.electrical.core.geometry;

import java.util.Arrays;
import java.util.List;

/**
 * Paint of a primitive: SVG-like presentation attributes with literal colours ({@code "none"} for no paint),
 * widths in tenths of a millimetre.
 */
public record Style(String fill, double fillOpacity, String stroke, double strokeOpacity, double strokeWidth, List<Double> dash,
                    boolean roundCap, boolean roundJoin) {

    public static final String NONE = "none";

    public Style {
        dash = List.copyOf(dash);
    }

    /** Fill and stroke. */
    public static Style box(String fill, String stroke, double width) {
        return new Style(fill, 1, stroke, 1, width, List.of(), false, false);
    }

    /** Fill only. */
    public static Style fill(String fill) {
        return new Style(fill, 1, NONE, 1, 0, List.of(), false, false);
    }

    /** Stroke only. */
    public static Style line(String stroke, double width) {
        return new Style(NONE, 1, stroke, 1, width, List.of(), false, false);
    }

    public Style withDash(double... pattern) {
        return new Style(fill, fillOpacity, stroke, strokeOpacity, strokeWidth, Arrays.stream(pattern).boxed().toList(),
                roundCap, roundJoin);
    }

    public Style withFillOpacity(double opacity) {
        return new Style(fill, opacity, stroke, strokeOpacity, strokeWidth, dash, roundCap, roundJoin);
    }

    public Style withStrokeOpacity(double opacity) {
        return new Style(fill, fillOpacity, stroke, opacity, strokeWidth, dash, roundCap, roundJoin);
    }

    public Style rounded() {
        return new Style(fill, fillOpacity, stroke, strokeOpacity, strokeWidth, dash, true, true);
    }

    public Style roundJoined() {
        return new Style(fill, fillOpacity, stroke, strokeOpacity, strokeWidth, dash, roundCap, true);
    }

    public boolean hasFill() {
        return !NONE.equals(fill);
    }

    public boolean hasStroke() {
        return !NONE.equals(stroke) && strokeWidth > 0;
    }
}
