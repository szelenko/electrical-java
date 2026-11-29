package app.electrical.core.geometry;

import static app.electrical.core.geometry.Art.rect;
import static app.electrical.core.geometry.Art.text;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import java.util.ArrayList;
import java.util.List;

/** Surge protector, socket and indicator lamp: common frame with a role caption per terminal plus the symbol. */
final class AccessoryArt {

    private static final int STRIP = 110;
    private static final int PANEL_TOP = 150;
    private static final String[] ROLE_NAMES = {"L", "L2", "L3", "N", "PE"};

    private AccessoryArt() {
    }

    /** "L" / "L1" (role 0 of a 3-phase accessory) / "L2" / "L3" / "N" / "PE"; "?" for an unknown role. */
    static String roleName(int role, AccessoryPhases phases) {
        if (role == 0) {
            return phases == AccessoryPhases.THREE ? "L1" : "L";
        }
        return role > 0 && role < ROLE_NAMES.length ? ROLE_NAMES[role] : "?";
    }

    static List<Primitive> of(Styles s, Accessory a, ElementBox box) {
        List<Primitive> out = new ArrayList<>();
        double cx = box.x() + box.w() / 2.0;
        out.add(rect(box.x(), box.y(), box.w(), box.h(), 10, s.deviceBody(true)));
        out.add(rect(box.x() + 6, box.y(), box.w() - 12, STRIP, 0, s.strip));
        out.add(rect(box.x() + 6, box.y() + box.h() - STRIP, box.w() - 12, STRIP, 0, s.strip));
        for (Terminals.ElementTerminal p : Terminals.elementTerminals(box)) {
            boolean top = p.y() == box.y();
            double pitch = (double) box.w() / p.slots();
            Art.screwHead(s, out, p.x(), top ? box.y() + 58 : box.y() + box.h() - 58, Math.min(30, pitch * 0.4));
            out.add(text(p.x(), top ? box.y() + STRIP + 30 : box.y() + box.h() - STRIP - 10,
                    roleName(p.index(), a.phases()), Math.min(24, Math.floor(pitch * 0.55)), 600, Anchor.MIDDLE,
                    s.palette().muted()));
        }
        double panelX = box.x() + 14;
        double panelY = box.y() + PANEL_TOP;
        double panelW = box.w() - 28;
        double panelH = box.h() - 2.0 * PANEL_TOP;
        out.add(rect(panelX, panelY, panelW, panelH, 8, s.front));
        if (!a.marking().isEmpty()) {
            out.add(text(cx, panelY + 48, a.marking(), 36, 600, Anchor.MIDDLE, s.palette().caption())
                    .fitted(Art.fitWidth(a.marking(), 36, panelW - 8)));
        }
        switch (a.type()) {
            case SPD -> spd(s, out, box, cx);
            case SOCKET -> socket(s, out, box, cx);
            case LAMP -> lamp(s, out, a, box, cx);
        }
        if (!a.label().isEmpty()) {
            out.add(text(cx, panelY + panelH - 24, a.label(), 28, 400, Anchor.MIDDLE, s.palette().caption())
                    .fitted(Art.fitWidth(a.label(), 28, panelW - 8)));
        }
        return out;
    }

    private static void spd(Styles s, List<Primitive> out, ElementBox box, double x) {
        double top = box.y() + 280;
        double amp = Math.min(34, box.w() * 0.14);
        List<PathCommand> zigzag = new ArrayList<>();
        zigzag.add(new PathCommand.MoveTo(x, top));
        zigzag.add(new PathCommand.LineTo(x, top + 30));
        for (int i = 0; i < 6; i++) {
            zigzag.add(new PathCommand.LineTo(x + (i % 2 == 0 ? -amp : amp), top + 50 + i * 35));
        }
        zigzag.add(new PathCommand.LineTo(x, top + 285));
        zigzag.add(new PathCommand.LineTo(x, top + 340));
        out.add(new Primitive.Path(zigzag, s.symbol));
        out.add(new Primitive.Path(List.of(new PathCommand.MoveTo(x - amp * 2, top + 250),
                new PathCommand.LineTo(x + amp * 2, top + 90)), s.symbol));
        double hx = x + amp * 2;
        double hy = top + 90;
        out.add(new Primitive.Polygon(List.of(new double[] {hx, hy}, new double[] {hx - 26, hy + 8},
                new double[] {hx - 8, hy + 30}), s.symbolFill));
    }

    private static void socket(Styles s, List<Primitive> out, ElementBox box, double cx) {
        double cy = box.y() + 450;
        double r = Math.min(box.w() * 0.32, 180);
        double pinDx = r * 0.52;
        double pinR = r * 0.13;
        double clipW = r * 0.3;
        double clipH = r * 0.16;
        out.add(new Primitive.Circle(cx, cy, r, s.slot));
        out.add(new Primitive.Circle(cx, cy, r * 0.82, s.button));
        out.add(new Primitive.Circle(cx - pinDx, cy, pinR, Styles.HOLE));
        out.add(new Primitive.Circle(cx + pinDx, cy, pinR, Styles.HOLE));
        out.add(rect(cx - clipW / 2, cy - r * 0.82, clipW, clipH, 0, s.symbolFill));
        out.add(rect(cx - clipW / 2, cy + r * 0.82 - clipH, clipW, clipH, 0, s.symbolFill));
    }

    private static void lamp(Styles s, List<Primitive> out, Accessory a, ElementBox box, double cx) {
        String[] colours = a.phases() == AccessoryPhases.THREE
                ? new String[] {Colours.YELLOW, Colours.GREEN, Colours.RED} : new String[] {Colours.GREEN};
        boolean single = colours.length == 1;
        double r = single ? Math.min(box.w() * 0.3, 52) : Math.min(box.w() * 0.22, 38);
        double gap = single ? 0 : 120;
        double middle = box.y() + 450;
        for (int i = 0; i < colours.length; i++) {
            double y = middle + (i - (colours.length - 1) / 2.0) * gap;
            out.add(new Primitive.Circle(cx, y, r, s.lens(colours[i])));
            out.add(new Primitive.Circle(cx - r * 0.3, y - r * 0.3, r * 0.22,
                    Style.fill("#ffffff").withFillOpacity(0.55)));
        }
    }
}
