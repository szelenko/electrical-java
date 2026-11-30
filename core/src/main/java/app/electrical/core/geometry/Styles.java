package app.electrical.core.geometry;

import static app.electrical.core.geometry.Style.box;
import static app.electrical.core.geometry.Style.fill;
import static app.electrical.core.geometry.Style.line;

import app.electrical.core.model.CrossSection;

/**
 * Paint of every drawing role (the web print styles); one place, no colours in shape code. The themed chrome comes
 * from a {@link SchematicPalette} ({@link #of}); the fixed colours (lever, stripes, test button, LEDs ...) and the
 * wire colours never change with the theme.
 */
public final class Styles {

    // fixed colours beside the theme: lever, stripes, test button, LEDs ...
    public static final String LEVER_ON = "#c62828";
    public static final String LEVER_OFF = "#2b2f36";
    public static final String DISPLAY = "#1c1f24";
    public static final String TRANSIT = "#e0a100";

    public static final Style STRIPES = box(Style.NONE, Colours.YELLOW, 12).withDash(30, 30);
    /** Inset of the green-yellow frame from a block body edge: (12 + 6) / 2, tenths of a mm. */
    public static final double STRIPES_INSET = 9;
    /** Inset of the green-yellow frame from a busbar body edge: (12 + 4) / 2, tenths of a mm. */
    public static final double STRIPES_INSET_BUSBAR = 8;
    private static final double STRIPES_RADIUS = 2;
    public static final Style TRANSIT_MARK = fill(TRANSIT);
    public static final Style TEST_BUTTON = box(Colours.YELLOW, "#8a6d00", 4);
    public static final Style DISPLAY_FILL = fill(DISPLAY);
    public static final Style HOLE = fill(DISPLAY);
    public static final Style ATS_HANDLE = box(LEVER_ON, "#7f1717", 5);
    public static final Style ATS_POINTER = line("#ffffff", 14).rounded();

    private static final Styles LIGHT = new Styles(SchematicPalette.LIGHT);
    private static final Styles DARK = new Styles(SchematicPalette.DARK);

    private final SchematicPalette palette;
    public final Style sheet;
    public final Style rail;
    public final Style groove;
    public final Style rowBand;
    public final Style blockBar;
    public final Style terminal;
    public final Style strip;
    public final Style front;
    public final Style screwHead;
    public final Style screwSlot;
    public final Style slot;
    public final Style button;
    public final Style symbol;
    public final Style symbolFill;
    public final Style atsBody;
    public final Style atsCover;

    private Styles(SchematicPalette p) {
        this.palette = p;
        sheet = box(p.sheet(), p.border(), 4);
        rail = box(p.rail(), p.railEdge(), 4);
        groove = line(p.railEdge(), 6);
        rowBand = box(p.frame(), p.railEdge(), 4).withFillOpacity(0.05).withDash(20, 12);
        blockBar = line(p.frame(), 8);
        terminal = box(p.sheet(), p.frame(), 6);
        strip = fill(p.deviceAlt());
        front = box(p.sheet(), p.rail(), 4);
        screwHead = box(p.part(), p.partEdge(), 4);
        screwSlot = line(p.frame(), 6).rounded();
        slot = box(p.part(), p.partEdge(), 4);
        button = box(p.deviceAlt(), p.partEdge(), 4);
        symbol = line(p.caption(), 8).rounded();
        symbolFill = fill(p.caption());
        atsBody = box(p.device(), p.frame(), 6);
        atsCover = fill(p.partStrong());
    }

    /** The green-yellow marking: a thin dashed frame inside a body rect (never a negative size). */
    static Primitive stripes(double x, double y, double w, double h, double inset) {
        return Art.rect(x + inset, y + inset, Math.max(0, w - 2 * inset),
                Math.max(0, h - 2 * inset), STRIPES_RADIUS, STRIPES);
    }

    /** The paint of a palette. */
    public static Styles of(SchematicPalette palette) {
        if (palette.equals(SchematicPalette.LIGHT)) {
            return LIGHT;
        }
        return palette.equals(SchematicPalette.DARK) ? DARK : new Styles(palette);
    }

    public SchematicPalette palette() {
        return palette;
    }

    public Style deviceBody(boolean on) {
        return box(on ? palette.device() : palette.deviceAlt(), palette.frame(), 6);
    }

    public Style cableBox(CableKind kind) {
        return kind == CableKind.INPUT ? box(palette.inputFill(), palette.input(), 6)
                : box(palette.outputFill(), palette.output(), 6);
    }

    public String cableBoxColour(CableKind kind) {
        return kind == CableKind.INPUT ? palette.input() : palette.output();
    }

    public Style blockBody(String fill) {
        return box(fill, palette.frame(), 6);
    }

    public static Style busbar(String fill) {
        return box(fill, "#5c4306", 4);
    }

    public static Style lever(boolean on) {
        return fill(on ? LEVER_ON : LEVER_OFF);
    }

    public Style lens(String fill) {
        return box(fill, palette.frame(), 4);
    }

    public Style stateWindow(boolean on) {
        return box(on ? Colours.GREEN : palette.partStrong(), palette.frame(), 4);
    }

    public Style led(boolean on) {
        return fill(on ? Colours.GREEN : palette.partStrong());
    }

    public Style atsLed(boolean on) {
        return box(on ? Colours.GREEN : palette.partStrong(), palette.frame(), 3);
    }

    /** Text colour of the I / O captions: active = caption colour, otherwise the muted part colour. */
    public String io(boolean active) {
        return active ? palette.caption() : palette.partStrong();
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
