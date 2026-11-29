package app.electrical.core.pdf;

import app.electrical.core.geometry.Terminals;
import java.math.BigDecimal;

/**
 * Sheet size and margins of an export (the web backend's {@code PageGeometry}). The bottom margin is reserved for the
 * stamp; the printable box is what is left and is the area the schematic is fitted to.
 */
public record PageGeometry(double widthMm, double heightMm) {

    public static final double MARGIN_SIDE_MM = 10;
    public static final double MARGIN_TOP_MM = 10;
    public static final double MARGIN_BOTTOM_MM = 18;
    /** Room around the drawing so the outermost strokes are not clipped. */
    public static final double DRAWING_PAD_MM = 5;
    /** Below this scale a drawing is hard to read on A4 (1:4). */
    public static final double MIN_A4_SCALE = 0.25;

    /** A drawing size in millimetres. */
    public record Size(double w, double h) {
    }

    /** The suggested paper and orientation for a drawing. */
    public record Suggestion(Paper paper, Orientation orientation) {
    }

    public static PageGeometry of(Paper paper, Orientation orientation) {
        return orientation == Orientation.LANDSCAPE ? new PageGeometry(paper.heightMm(), paper.widthMm())
                : new PageGeometry(paper.widthMm(), paper.heightMm());
    }

    public double printableWidthMm() {
        return widthMm - 2 * MARGIN_SIDE_MM;
    }

    public double printableHeightMm() {
        return heightMm - MARGIN_TOP_MM - MARGIN_BOTTOM_MM;
    }

    /** Scale (printed mm per drawing mm) of a drawing of the given size fitted to the printable area. */
    public double scale(Size drawing) {
        return Math.min(printableWidthMm() / drawing.w(), printableHeightMm() / drawing.h());
    }

    /** The size the schematic occupies on paper: the drawing bounds (including outside bends) plus the padding. */
    public static Size drawingSize(Terminals.Bounds bounds) {
        return new Size(bounds.w() / 10.0 + 2 * DRAWING_PAD_MM, bounds.h() / 10.0 + 2 * DRAWING_PAD_MM);
    }

    /** The dialog's initial choice: the drawing's orientation, A3 when A4 would print below about 1:4. */
    public static Suggestion suggest(Size drawing) {
        Orientation orientation = drawing.w() >= drawing.h() ? Orientation.LANDSCAPE : Orientation.PORTRAIT;
        Paper paper = of(Paper.A4, orientation).scale(drawing) < MIN_A4_SCALE ? Paper.A3 : Paper.A4;
        return new Suggestion(paper, orientation);
    }

    /** «1:4» for a reduction, «2:1» for an enlargement. */
    public static String formatScale(double scale) {
        if (scale < 1) {
            return "1:" + Math.round(1 / scale);
        }
        return BigDecimal.valueOf(Math.round(scale * 10), 1).stripTrailingZeros().toPlainString() + ":1";
    }
}
