package app.electrical.core.geometry;

/**
 * Drawing constants and the basic formulas of panel-domain "Drawing geometry". Every length is an integer number of
 * tenths of a millimetre ({@code u}, 1 u = 0.1 mm); derived points are computed with integer arithmetic only.
 */
public final class Geometry {

    /** One module = 17.5 mm. */
    public static final int MODULE = 175;
    /** Outer margin on every side except the input side. */
    public static final int MARGIN = 200;
    /** Margin on the input side and inset of the input cables from the sheet corner. */
    public static final int SHEET_INSET = 50;
    /** Gap between the inputs and the output zone on a shared top/bottom side. */
    public static final int IO_GAP = 200;
    public static final int CABLE_BOX_H = 250;
    public static final int CABLE_PAD = 25;
    public static final int CABLE_PITCH = 50;
    public static final int CABLE_GAP = 100;
    public static final int CABLE_LINE_GAP = 150;
    public static final int CABLE_ROW_GAP = 150;
    public static final int RAIL_H = 350;
    public static final int ELEMENT_H = 900;
    public static final int ROW_BLOCK_H = 250;
    public static final int VBLOCK_PITCH = 75;
    public static final int VBLOCK_INSET = 25;
    /** Auto-route stub length away from a terminal (editor only; later phases). */
    public static final int STUB = 100;
    public static final int BUSBAR_H = 60;
    /** Side of the square icon of a cable box. */
    public static final int CABLE_ICON = 50;
    /** Room kept free at each end of a cable box around the caption and the label. */
    public static final int CABLE_LABEL_INSET = 15;
    /** y offset of rail-block contact 0 below the block top (centres the 12 contacts on the 900 body). */
    public static final int VBLOCK_FIRST = 38;
    /** Maximum corner radius of a drawn wire: 3 mm. */
    public static final int CORNER_RADIUS = 30;

    private Geometry() {
    }

    /** x of terminal {@code i} of {@code n} on an item starting at {@code x0} with {@code widthModules} (half up). */
    public static int terminalX(int x0, int widthModules, int i, int n) {
        return x0 + (widthModules * MODULE * (2 * i + 1) + n) / (2 * n);
    }

    /** Length of a cable box along its side for {@code wireCount} wires. */
    public static int cableBoxLength(int wireCount) {
        return 2 * CABLE_PAD + wireCount * CABLE_PITCH;
    }

    /** Band depth for {@code lines} cable lines (0 when there are none). */
    public static int bandDepth(int lines) {
        return lines == 0 ? 0 : lines * CABLE_BOX_H + (lines - 1) * CABLE_LINE_GAP;
    }
}
