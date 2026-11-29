package app.electrical.core.geometry;

import static app.electrical.core.geometry.Geometry.CABLE_ICON;
import static app.electrical.core.geometry.Geometry.CABLE_LABEL_INSET;

/** Icon, caption and label positions of a cable box and text fitting (panel-domain "Cable box content"). */
public final class CableBoxContent {

    /** Depths measured from the box's outer edge (the edge away from the wire points), in u. */
    public static final int ICON_DEPTH = 20;
    public static final int CAPTION_DEPTH = 120;
    public static final int LABEL_DEPTH = 170;
    /** Normal text size (3.5 mm) and the smallest it is scaled down to (1.8 mm), in u. */
    public static final int TEXT_SIZE = 35;
    public static final int TEXT_MIN_SIZE = 18;
    /** Wire point of a cable box: visual dot radius including the stroke, and the stroke width. */
    public static final int DOT_R = 18;
    public static final int DOT_STROKE = 8;

    private static final double GLYPH_WIDTH = 0.6;

    /**
     * @param icon    centre of the {@code CABLE_ICON} square
     * @param rotated left/right boxes: icon and text are rotated -90 degrees (they read bottom to top)
     * @param room    room for a text along the box: its length without the inset at both ends
     */
    public record Content(Pt icon, Pt caption, Pt label, boolean rotated, int room) {
    }

    /** A text fitted into the room: scaled down first (not below 1.8 mm), then truncated with an ellipsis. */
    public record Fitted(String text, int size, boolean truncated) {
    }

    private CableBoxContent() {
    }

    /** Anchors of the icon, caption and label: centred along the box at the contract's depths from the outer edge. */
    public static Content of(CableBox box) {
        boolean horizontal = box.horizontal();
        int along = horizontal ? box.x() + box.w() / 2 : box.y() + box.h() / 2;
        int length = horizontal ? box.w() : box.h();
        return new Content(at(box, ICON_DEPTH + CABLE_ICON / 2, along), at(box, CAPTION_DEPTH, along),
                at(box, LABEL_DEPTH, along), !horizontal, length - 2 * CABLE_LABEL_INSET);
    }

    private static Pt at(CableBox box, int depth, int along) {
        return switch (box.side()) {
            case TOP -> new Pt(along, box.y() + depth);
            case BOTTOM -> new Pt(along, box.y() + box.h() - depth);
            case LEFT -> new Pt(box.x() + depth, along);
            case RIGHT -> new Pt(box.x() + box.w() - depth, along);
        };
    }

    /** Fits {@code text} into {@code room}. */
    public static Fitted fit(String text, int room) {
        int[] chars = text.codePoints().toArray();
        int n = chars.length;
        if (width(n, TEXT_SIZE) <= room) {
            return new Fitted(text, TEXT_SIZE, false);
        }
        int size = Math.max(TEXT_MIN_SIZE, (int) Math.floor(room / (n * GLYPH_WIDTH)));
        if (width(n, size) <= room) {
            return new Fitted(text, size, false);
        }
        int keep = Math.max(0, (int) Math.floor(room / (TEXT_MIN_SIZE * GLYPH_WIDTH)) - 1);
        String cut = new String(chars, 0, Math.min(keep, n)) + "…";
        return new Fitted(cut, TEXT_MIN_SIZE, true);
    }

    private static double width(int chars, int size) {
        return chars * size * GLYPH_WIDTH;
    }
}
