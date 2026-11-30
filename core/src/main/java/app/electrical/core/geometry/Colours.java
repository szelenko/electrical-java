package app.electrical.core.geometry;

import app.electrical.core.model.ItemColour;
import app.electrical.core.model.WireColour;

/** Colours of the drawing: the domain colours (never themed) and the light schematic chrome (the web light theme). */
public final class Colours {

    // ---- domain colours ----
    public static final String BLACK = "#1a1a1a";
    public static final String BROWN = "#7b4a1e";
    public static final String RED = "#d32f2f";
    public static final String BLUE = "#1e5bd6";
    public static final String GREY = "#8a8f98";
    public static final String GREEN = "#2e9d3a";
    /** Overlay of the green-yellow wire and of stripes. */
    public static final String YELLOW = "#f2c200";
    /** Fill of a block or busbar without a colour. */
    public static final String BLOCK_GREY = "#cfd4dc";
    public static final String SHORT_CIRCUIT_HALO = "#ff00ff";

    // ---- schematic chrome (light) ----
    public static final String CANVAS = "#f4f6f9";
    public static final String SHEET = "#ffffff";
    public static final String BORDER = "#c3cad4";
    public static final String RAIL = "#c9ced6";
    public static final String RAIL_EDGE = "#8a93a0";
    public static final String DEVICE = "#fafbfc";
    public static final String DEVICE_ALT = "#e8ebef";
    public static final String PART = "#cfd4dc";
    public static final String PART_EDGE = "#8d96a3";
    public static final String PART_STRONG = "#aeb4bd";
    public static final String FRAME = "#3b4658";
    /** Casing of an energised wire on the light theme (print too). */
    public static final String CASING = "#3b4658";
    public static final String CAPTION = "#1f2733";
    public static final String MUTED = "#55606f";
    public static final String INPUT = "#b26a00";
    public static final String INPUT_FILL = "#fff0d0";
    public static final String OUTPUT = "#0f7a63";
    public static final String OUTPUT_FILL = "#d6f3ea";

    private Colours() {
    }

    /** The hex colour of a wire colour. */
    public static String of(WireColour colour) {
        return switch (colour) {
            case BLACK -> BLACK;
            case BROWN -> BROWN;
            case RED -> RED;
            case BLUE -> BLUE;
            case GREY -> GREY;
            case GREEN_YELLOW -> GREEN;
        };
    }

    /** The fill of a terminal block or busbar: its wire colour or the grey default. */
    public static String itemFill(ItemColour colour) {
        return colour.wireColour().map(Colours::of).orElse(BLOCK_GREY);
    }

    /** Colour of a busbar feed by role (L/L1 brown, N blue, L2 black, L3 grey). */
    public static String feed(int role) {
        return switch (role) {
            case 1 -> BLUE;
            case 2 -> BLACK;
            case 3 -> GREY;
            default -> BROWN;
        };
    }
}
