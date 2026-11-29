package app.electrical.core.geometry;

import static app.electrical.core.geometry.Style.box;
import static app.electrical.core.geometry.Style.fill;
import static app.electrical.core.geometry.Style.line;

import app.electrical.core.model.CrossSection;

/** Paint of every drawing role (the web print styles, light theme); one place, no colours in shape code. */
public final class Styles {

    // fixed colours beside the theme: lever, stripes, test button, LEDs ...
    public static final String LEVER_ON = "#c62828";
    public static final String LEVER_OFF = "#2b2f36";
    public static final String DISPLAY = "#1c1f24";
    public static final String TRANSIT = "#e0a100";

    public static final Style SHEET = box(Colours.SHEET, Colours.BORDER, 4);
    public static final Style RAIL = box(Colours.RAIL, Colours.RAIL_EDGE, 4);
    public static final Style GROOVE = line(Colours.RAIL_EDGE, 6);
    public static final Style ROW_BAND = box(Colours.FRAME, Colours.RAIL_EDGE, 4).withFillOpacity(0.05)
            .withDash(20, 12);
    public static final Style STRIPES = box(Style.NONE, Colours.YELLOW, 40).withDash(30, 30);
    public static final Style BLOCK_BAR = line(Colours.FRAME, 8);
    public static final Style TERMINAL = box(Colours.SHEET, Colours.FRAME, 6);
    public static final Style STRIP = fill(Colours.DEVICE_ALT);
    public static final Style FRONT = box(Colours.SHEET, Colours.RAIL, 4);
    public static final Style TRANSIT_MARK = fill(TRANSIT);
    public static final Style SCREW_HEAD = box(Colours.PART, Colours.PART_EDGE, 4);
    public static final Style SCREW_SLOT = line(Colours.FRAME, 6).rounded();
    public static final Style SLOT = box(Colours.PART, Colours.PART_EDGE, 4);
    public static final Style TEST_BUTTON = box(Colours.YELLOW, "#8a6d00", 4);
    public static final Style DISPLAY_FILL = fill(DISPLAY);
    public static final Style BUTTON = box(Colours.DEVICE_ALT, Colours.PART_EDGE, 4);
    public static final Style SYMBOL = line(Colours.CAPTION, 8).rounded();
    public static final Style SYMBOL_FILL = fill(Colours.CAPTION);
    public static final Style HOLE = fill(DISPLAY);
    public static final Style ATS_BODY = box(Colours.DEVICE, Colours.FRAME, 6);
    public static final Style ATS_COVER = fill(Colours.PART_STRONG);
    public static final Style ATS_HANDLE = box(LEVER_ON, "#7f1717", 5);
    public static final Style ATS_POINTER = line("#ffffff", 14).rounded();

    private Styles() {
    }

    public static Style deviceBody(boolean on) {
        return box(on ? Colours.DEVICE : Colours.DEVICE_ALT, Colours.FRAME, 6);
    }

    public static Style cableBox(CableKind kind) {
        return kind == CableKind.INPUT ? box(Colours.INPUT_FILL, Colours.INPUT, 6)
                : box(Colours.OUTPUT_FILL, Colours.OUTPUT, 6);
    }

    public static String cableBoxColour(CableKind kind) {
        return kind == CableKind.INPUT ? Colours.INPUT : Colours.OUTPUT;
    }

    public static Style blockBody(String fill) {
        return box(fill, Colours.FRAME, 6);
    }

    public static Style busbar(String fill) {
        return box(fill, "#5c4306", 4);
    }

    public static Style lever(boolean on) {
        return fill(on ? LEVER_ON : LEVER_OFF);
    }

    public static Style lens(String fill) {
        return box(fill, Colours.FRAME, 4);
    }

    public static Style stateWindow(boolean on) {
        return box(on ? Colours.GREEN : Colours.PART_STRONG, Colours.FRAME, 4);
    }

    public static Style led(boolean on) {
        return fill(on ? Colours.GREEN : Colours.PART_STRONG);
    }

    public static Style atsLed(boolean on) {
        return box(on ? Colours.GREEN : Colours.PART_STRONG, Colours.FRAME, 3);
    }

    /** Text colour of the I / O captions: active = caption colour, otherwise the muted part colour. */
    public static String io(boolean active) {
        return active ? Colours.CAPTION : Colours.PART_STRONG;
    }

    /** Wire stroke width in tenths of a millimetre by cross-section (1.3 / 1.3 / 1.5 / 1.8 / 2.2 mm). */
    public static int wireWidth(CrossSection crossSection) {
        return switch (crossSection) {
            case MM2_1, MM2_1_5 -> 13;
            case MM2_2_5 -> 15;
            case MM2_4 -> 18;
            case MM2_6 -> 22;
        };
    }
}
