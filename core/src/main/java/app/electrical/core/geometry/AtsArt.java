package app.electrical.core.geometry;

import static app.electrical.core.geometry.Art.rect;
import static app.electrical.core.geometry.Art.text;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Phases;
import java.util.ArrayList;
import java.util.List;

/** An automatic transfer switch: two terminal groups (source A and B), a red rotary handle and two indicator lights. */
final class AtsArt {

    private static final int STRIP = 110;
    private static final String[] INPUT_LINES = {"L", "N", "L", "N", "L2", "L3", "L2", "L3"};
    private static final String[] OUTPUT_LINES = {"L", "N", "L2", "L3"};

    private AtsArt() {
    }

    /** Line name of an input role (the first line is "L1" on a 3-phase ATS). */
    static String inputLine(int role, boolean threePhase) {
        String line = role >= 0 && role < INPUT_LINES.length ? INPUT_LINES[role] : "?";
        return threePhase && line.equals("L") ? "L1" : line;
    }

    /** Line name of an output role. */
    static String outputLine(int role, boolean threePhase) {
        String line = role >= 0 && role < OUTPUT_LINES.length ? OUTPUT_LINES[role] : "?";
        return threePhase && line.equals("L") ? "L1" : line;
    }

    static List<Primitive> of(Styles s, Ats ats, ElementBox box, Captions captions) {
        List<Primitive> out = new ArrayList<>();
        double cx = box.x() + box.w() / 2.0;
        boolean swapped = ats.sidesSwapped();
        boolean three = ats.phases() == Phases.THREE;
        TerminalRoles roles = TerminalRoles.ats(three);
        int widthModules = box.widthModules();
        double groupLabelY = swapped ? box.y() + box.h() - 118 - (three ? 30 : 0) : box.y() + 142 + (three ? 30 : 0);
        List<Integer> inXs = new ArrayList<>();
        for (int slot = 0; slot < roles.input().size(); slot++) {
            inXs.add(Geometry.terminalX(box.x(), widthModules, slot, roles.input().size()));
        }
        List<Integer> outXs = new ArrayList<>();
        for (int slot = 0; slot < roles.output().size(); slot++) {
            outXs.add(Geometry.terminalX(box.x(), widthModules, slot, roles.output().size()));
        }
        double inY = swapped ? box.y() + box.h() - 58 : box.y() + 58;
        double outY = swapped ? box.y() + 58 : box.y() + box.h() - 58;
        double screwR = Math.min(30, ((double) box.w() / roles.input().size()) * 0.4);
        double handleY = box.y() + box.h() / 2.0;
        double r = Math.min(80, box.w() / 5.0);
        double panelW = box.w() - 28;

        out.add(rect(box.x(), box.y(), box.w(), box.h(), 10, s.atsBody));
        out.add(rect(box.x() + 6, box.y(), box.w() - 12, STRIP, 0, s.strip));
        out.add(rect(box.x() + 6, box.y() + box.h() - STRIP, box.w() - 12, STRIP, 0, s.strip));
        inXs.forEach(x -> Art.screwHead(s, out, x, inY, screwR));
        outXs.forEach(x -> Art.screwHead(s, out, x, outY, screwR));
        out.add(rect(box.x() + 14, box.y() + 150, panelW, box.h() - 300, 8, s.front));
        out.add(rect(box.x() + 14, handleY - r - 55, panelW, 2 * r + 175, 0, s.atsCover));
        if (three) {
            double topY = box.y() + 134;
            double bottomY = box.y() + box.h() - 116;
            for (int slot = 0; slot < inXs.size(); slot++) {
                out.add(text(inXs.get(slot), swapped ? bottomY : topY, inputLine(roles.input().get(slot), true), 24, 600,
                        Anchor.MIDDLE, s.palette().muted()));
            }
            for (int slot = 0; slot < outXs.size(); slot++) {
                out.add(text(outXs.get(slot), swapped ? topY : bottomY, outputLine(roles.output().get(slot), true), 24,
                        600, Anchor.MIDDLE, s.palette().muted()));
            }
        }
        int half = inXs.size() / 2;
        out.add(text(centre(inXs.subList(0, half)), groupLabelY, captions.atsSourceA(), 32, 700, Anchor.MIDDLE,
                s.palette().caption()));
        out.add(text(centre(inXs.subList(half, inXs.size())), groupLabelY, captions.atsSourceB(), 32, 700,
                Anchor.MIDDLE, s.palette().caption()));
        if (!ats.marking().isEmpty()) {
            out.add(text(cx, box.y() + 205, ats.marking(), 36, 600, Anchor.MIDDLE, s.palette().caption())
                    .fitted(Art.fitWidth(ats.marking(), 36, panelW - 8)));
        }
        out.add(text(cx - r - 40, handleY + 12, captions.atsSourceA(), 34, 700, Anchor.MIDDLE, s.palette().caption()));
        out.add(text(cx, handleY - r - 18, "0", 34, 700, Anchor.MIDDLE, s.palette().caption()));
        out.add(text(cx + r + 40, handleY + 12, captions.atsSourceB(), 34, 700, Anchor.MIDDLE, s.palette().caption()));
        out.add(new Primitive.Circle(cx, handleY, r, Styles.ATS_HANDLE));
        double angle = Math.toRadians(switch (ats.state()) {
            case A -> -50;
            case OFF -> 0;
            case B -> 50;
        });
        double length = r * 0.85;
        out.add(new Primitive.Line(cx, handleY, cx + length * Math.sin(angle), handleY - length * Math.cos(angle),
                Styles.ATS_POINTER));
        out.add(new Primitive.Circle(cx - 60, handleY + r + 60, 14, s.atsLed(ats.state() == AtsState.A)));
        out.add(new Primitive.Circle(cx + 60, handleY + r + 60, 14, s.atsLed(ats.state() == AtsState.B)));
        String name = ats.label().isEmpty() ? captions.atsName() : captions.atsName() + " " + ats.label();
        out.add(text(cx, box.y() + box.h() - 190, name, 28, 400, Anchor.MIDDLE, s.palette().caption())
                .fitted(Art.fitWidth(name, 28, panelW - 8)));
        return out;
    }

    private static double centre(List<Integer> xs) {
        return xs.stream().mapToInt(Integer::intValue).sum() / (double) xs.size();
    }
}
