package app.electrical.core.geometry;

/**
 * The themed chrome colours of the schematic (sheet, rails, device bodies, frames, captions, highlights; the
 * web {@code schematicColours}). Wire colours and the short-circuit halo are domain colours ({@link Colours})
 * and never change with the theme. {@link #LIGHT} equals the constants of {@link Colours}; the PDF always uses it.
 */
public record SchematicPalette(String canvas, String sheet, String border, String rail, String railEdge,
                               String device, String deviceAlt, String part, String partEdge, String partStrong,
                               String frame, String caption, String muted, String bend, String selection,
                               String hover, String error, String casing, String input, String inputFill,
                               String output, String outputFill) {

    public static final SchematicPalette LIGHT = new SchematicPalette(
            Colours.CANVAS, Colours.SHEET, Colours.BORDER, Colours.RAIL, Colours.RAIL_EDGE, Colours.DEVICE,
            Colours.DEVICE_ALT, Colours.PART, Colours.PART_EDGE, Colours.PART_STRONG, Colours.FRAME,
            Colours.CAPTION, Colours.MUTED, "#0a64d6", "#0a64d6", "#4f8fe0", "#b00020", Colours.CASING,
            Colours.INPUT, Colours.INPUT_FILL, Colours.OUTPUT, Colours.OUTPUT_FILL);

    public static final SchematicPalette DARK = new SchematicPalette(
            "#16191e", "#20252c", "#3a424d", "#4a525d", "#7b8594", "#2b313a", "#363d48", "#434b57", "#7b8594",
            "#69727f", "#9aa5b4", "#e3e8ef", "#a3adbb", "#8ab4ff", "#8ab4ff", "#6f9be0", "#ff6b81", "#e3e8ef",
            "#ffb74d", "#4a3716", "#4fd1b0", "#143d34");

    /** The palette of a dark or light theme. */
    public static SchematicPalette of(boolean dark) {
        return dark ? DARK : LIGHT;
    }
}
