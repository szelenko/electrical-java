package app.electrical.core.geometry;

import java.util.List;

/** A drawing primitive in tenths of a millimetre; the UI maps each one to a shape without knowing any rule. */
public sealed interface Primitive {

    record Rect(double x, double y, double w, double h, double rx, Style style) implements Primitive {
    }

    record Circle(double cx, double cy, double r, Style style) implements Primitive {
    }

    record Line(double x1, double y1, double x2, double y2, Style style) implements Primitive {
    }

    record Polygon(List<double[]> points, Style style) implements Primitive {
        public Polygon {
            points = List.copyOf(points);
        }
    }

    record Path(List<PathCommand> commands, Style style) implements Primitive {
        public Path {
            commands = List.copyOf(commands);
        }
    }

    /**
     * A single-line text. {@code (x, y)} is the baseline anchor (the vertical middle when {@code centred}); text wider
     * than {@code fitWidth} (when positive) is compressed horizontally to it; the text is rotated by {@code rotation}
     * degrees (negative = counter-clockwise) about {@code (x, y)}.
     */
    record Label(double x, double y, String text, double size, int weight, Anchor anchor, boolean centred,
                 double rotation, double fitWidth, String fill, String haloColour, double haloWidth)
            implements Primitive {

        /** A plain label without halo, rotation or fitting. */
        public static Label of(double x, double y, String text, double size, int weight, Anchor anchor, String fill) {
            return new Label(x, y, text, size, weight, anchor, false, 0, 0, fill, Style.NONE, 0);
        }

        public Label fitted(double width) {
            return new Label(x, y, text, size, weight, anchor, centred, rotation, width, fill, haloColour, haloWidth);
        }

        public Label rotated(double degrees) {
            return new Label(x, y, text, size, weight, anchor, centred, degrees, fitWidth, fill, haloColour, haloWidth);
        }

        public Label centredVertically() {
            return new Label(x, y, text, size, weight, anchor, true, rotation, fitWidth, fill, haloColour, haloWidth);
        }

        /** The same text with a coloured outline under the fill (drawn by the UI as two stacked texts). */
        public Label halo(String colour, double width) {
            return new Label(x, y, text, size, weight, anchor, centred, rotation, fitWidth, fill, colour, width);
        }
    }

    /** A 24 x 24 path icon scaled to {@code size}, centred on {@code (cx, cy)} and rotated by {@code rotation} degrees. */
    record Icon(String path, double cx, double cy, double size, double rotation, String fill) implements Primitive {
    }

    /** Horizontal anchor of a label. */
    enum Anchor {
        START, MIDDLE, END
    }
}
