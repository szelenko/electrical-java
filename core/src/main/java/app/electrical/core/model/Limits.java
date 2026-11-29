package app.electrical.core.model;

/** All domain limits, text limits and defaults, defined once (mirror of the backend constraints). */
public final class Limits {

    private Limits() {
    }

    /** Also file-load sanity caps, see {@link #MAX_WIRES}. */
    public static final int MAX_INPUT_CABLES = 20;
    public static final int MAX_OUTPUT_CABLES = 100;
    public static final int MIN_CABLE_WIRES = 1;
    public static final int MAX_CABLE_WIRES = 4;
    public static final int MAX_RAILS = 8;

    /**
     * File-load sanity caps (they bound the work done on a loaded file; mirror of the backend's denial-of-service
     * limits, not product rules): cables, wires, bends per wire, bends per panel and reported violations
     * ({@code PanelValidator.MAX_VIOLATIONS}).
     */
    public static final int MAX_WIRES = 5000;
    public static final int MAX_BENDS_PER_WIRE = 50;
    public static final int MAX_TOTAL_BENDS = 20000;

    /** Panel-wide rail width in modules (also the capacity of both terminal rows). */
    public static final int MIN_RAIL_WIDTH = 1;
    public static final int MAX_RAIL_WIDTH = 60;
    public static final int DEFAULT_RAIL_WIDTH_MODULES = 60;

    public static final int MAX_POLES_PER_MODULE = 4;
    public static final int ATS_MIN_WIDTH = 2;
    public static final int ATS_INPUTS = 4;
    public static final int ATS_OUTPUTS = 2;
    public static final int ATS_INPUTS_3P = 8;
    public static final int ATS_OUTPUTS_3P = 4;

    /** Contacts per module of a terminal-row block (width = ceil(contacts / 2)). */
    public static final int MAX_TERMINALS_PER_MODULE = 2;
    public static final int MAX_ROW_BLOCKS = 60;
    public static final int MAX_ROW_BLOCK_TERMINALS = 60;
    public static final int MAX_RAIL_BLOCK_TERMINALS = 12;

    public static final int MAX_BUSBARS_PER_RAIL = 30;
    public static final int MIN_BUSBAR_COUNT = 2;
    public static final int MAX_BUSBAR_COUNT = 60;

    /** Text limits count Unicode code points. */
    public static final int MAX_LABEL_LENGTH = 16;
    public static final int MAX_MARKING_LENGTH = 6;
    public static final int MAX_DESCRIPTION_LENGTH = 255;
    public static final int MAX_CABLE_LABEL_LENGTH = 16;
    public static final int MAX_PANEL_NAME_LENGTH = 100;

    /**
     * Decimal values are stored as fixed-scale integers: the scale is the number of decimal places of the
     * online limit (voltage 99999.9 V, spacing 99999.9 mm: tenths; frequency and cross-section 999.99:
     * hundredths). The maxima are in stored units; conversion to decimals happens only at the codec/UI edge.
     */
    public static final int SCALE_VOLTAGE = 1;
    public static final int MAX_VOLTAGE_TENTHS = 999_999;
    public static final int SCALE_FREQUENCY = 2;
    public static final int MAX_FREQUENCY_HUNDREDTHS = 99_999;
    public static final int SCALE_CABLE_CROSS_SECTION = 2;
    public static final int MAX_CABLE_CROSS_SECTION_HUNDREDTHS = 99_999;
    public static final int SCALE_SPACING = 1;
    public static final int MAX_SPACING_TENTHS = 999_999;
    /** Bend coordinates are integer tenths of a millimetre, 0 to 99999.9 mm. */
    public static final int MAX_COORD_U = 999999;

    public static final int DEFAULT_VOLTAGE_TENTHS = 2300;
    public static final int DEFAULT_FREQUENCY_HUNDREDTHS = 5000;
    public static final int DEFAULT_CABLE_CROSS_SECTION_HUNDREDTHS = 400;
    public static final int DEFAULT_RAIL_SPACING_TENTHS = 1500;

    /** Most poles of a device of {@code widthModules} (without a coil). */
    public static int maxPolesForWidth(int widthModules) {
        return Math.max(1, Math.min(widthModules, MAX_RAIL_WIDTH) * MAX_POLES_PER_MODULE);
    }

    /** Most poles of a coil device: the coil takes one slot on each edge. */
    public static int maxCoilPolesForWidth(int widthModules) {
        return Math.max(1, maxPolesForWidth(widthModules) - 1);
    }

    /** Width of a terminal-row block: exactly {@code ceil(contacts / 2)} modules. */
    public static int rowBlockWidth(int terminalCount) {
        return Math.max(1, (terminalCount + MAX_TERMINALS_PER_MODULE - 1) / MAX_TERMINALS_PER_MODULE);
    }
}
