package app.electrical.core.geometry;

import app.electrical.core.geometry.Primitive.Anchor;
import java.util.List;

/** Small helpers shared by the shape builders. */
final class Art {

    private Art() {
    }

    /** Width a text of {@code size} would have by the estimate of 0.6 em per glyph. */
    static double estimate(String text, double size) {
        return text.codePointCount(0, text.length()) * size * 0.6;
    }

    /** Width to squeeze a text into when its estimated width exceeds {@code maxWidth}, otherwise 0 (no fitting). */
    static double fitWidth(String text, double size, double maxWidth) {
        return estimate(text, size) > maxWidth ? Math.max(10, Math.floor(maxWidth)) : 0;
    }

    static Primitive.Label text(double x, double y, String text, double size, int weight, Anchor anchor, String fill) {
        return Primitive.Label.of(x, y, text, size, weight, anchor, fill);
    }

    /** A screw-head terminal: a round head with a cross slot, turned by 30 degrees. */
    static void screwHead(Styles styles, List<Primitive> out, double x, double y, double r) {
        double slot = r * 0.63;
        double c = Math.cos(Math.toRadians(30));
        double s = Math.sin(Math.toRadians(30));
        out.add(new Primitive.Circle(x, y, r, styles.screwHead));
        out.add(new Primitive.Line(x - slot * c, y - slot * s, x + slot * c, y + slot * s, styles.screwSlot));
        out.add(new Primitive.Line(x + slot * s, y - slot * c, x - slot * s, y + slot * c, styles.screwSlot));
    }

    static Primitive.Rect rect(double x, double y, double w, double h, double rx, Style style) {
        return new Primitive.Rect(x, y, w, h, rx, style);
    }
}
