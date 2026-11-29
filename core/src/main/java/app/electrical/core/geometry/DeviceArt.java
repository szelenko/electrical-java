package app.electrical.core.geometry;

import static app.electrical.core.geometry.Art.rect;
import static app.electrical.core.geometry.Art.text;

import app.electrical.core.geometry.Primitive.Anchor;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import java.util.ArrayList;
import java.util.List;

/** The stylised front view of a device: common frame plus the controls of its style. No internal conductor lines. */
final class DeviceArt {

    private static final int STRIP = 110;
    private static final int PANEL_TOP = 150;

    private DeviceArt() {
    }

    static List<Primitive> of(Styles s, Device d, ElementBox box) {
        List<Primitive> out = new ArrayList<>();
        double cx = box.x() + box.w() / 2.0;
        boolean on = d.on();
        out.add(rect(box.x(), box.y(), box.w(), box.h(), 10, s.deviceBody(on)));
        out.add(rect(box.x() + 6, box.y(), box.w() - 12, STRIP, 0, s.strip));
        out.add(rect(box.x() + 6, box.y() + box.h() - STRIP, box.w() - 12, STRIP, 0, s.strip));

        boolean coil = d.hasCoil();
        int poles = d.poles().size();
        int slots = poles + (coil ? 1 : 0);
        double pitch = (double) box.w() / slots;
        double screwR = Math.min(30, pitch * 0.4);
        double markS = Math.min(12, pitch * 0.25);
        double markTop = box.y() + 58 + screwR + 6;
        double markBottom = box.y() + box.h() - 58 - screwR - 6;
        List<Integer> transit = new ArrayList<>();
        for (int i = 0; i < poles; i++) {
            int x = Geometry.terminalX(box.x(), box.widthModules(), i, slots);
            Art.screwHead(s, out, x, box.y() + 58, screwR);
            Art.screwHead(s, out, x, box.y() + box.h() - 58, screwR);
            if (d.poles().get(i).transit()) {
                transit.add(x);
            }
        }
        if (coil) {
            int coilX = Geometry.terminalX(box.x(), box.widthModules(), poles, slots);
            Art.screwHead(s, out, coilX, box.y() + 58, screwR);
            Art.screwHead(s, out, coilX, box.y() + box.h() - 58, screwR);
            out.add(text(coilX, box.y() + STRIP + 30, box.sidesSwapped() ? "A2" : "A1", 24, 600, Anchor.MIDDLE,
                    s.palette().muted()));
            out.add(text(coilX, box.y() + box.h() - STRIP - 10, box.sidesSwapped() ? "A1" : "A2", 24, 600,
                    Anchor.MIDDLE, s.palette().muted()));
        }
        double panelX = box.x() + 14;
        double panelY = box.y() + PANEL_TOP;
        double panelW = box.w() - 28;
        double panelH = box.h() - 2.0 * PANEL_TOP;
        out.add(rect(panelX, panelY, panelW, panelH, 8, s.front));
        for (int x : transit) {
            out.add(new Primitive.Polygon(List.of(new double[] {x - markS, markTop}, new double[] {x + markS, markTop},
                    new double[] {x, markTop + markS * 1.2}), Styles.TRANSIT_MARK));
            out.add(new Primitive.Polygon(List.of(new double[] {x - markS, markBottom},
                    new double[] {x + markS, markBottom}, new double[] {x, markBottom - markS * 1.2}),
                    Styles.TRANSIT_MARK));
        }
        if (!d.marking().isEmpty()) {
            out.add(text(cx, panelY + 48, d.marking(), 36, 600, Anchor.MIDDLE, s.palette().caption())
                    .fitted(Art.fitWidth(d.marking(), 36, panelW - 8)));
        }
        controls(s, out, d.style(), d, box, cx);
        if (!d.label().isEmpty()) {
            out.add(text(cx, panelY + panelH - 24, d.label(), 28, 400, Anchor.MIDDLE, s.palette().caption())
                    .fitted(Art.fitWidth(d.label(), 28, panelW - 8)));
        }
        return out;
    }

    private static void controls(Styles s, List<Primitive> out, DeviceStyle style, Device d, ElementBox box, double cx) {
        boolean on = d.on();
        double x = box.x();
        double y = box.y();
        double w = box.w();
        switch (style) {
            case BREAKER -> lever(s, out, cx, Math.min(w * 0.45, 90), y + 290, 300, 150, 40, 14, on, true);
            case SWITCH -> lever(s, out, cx, Math.min(w * 0.6, 220), y + 300, 300, 150, 40, 14, on, false);
            case RCD -> {
                lever(s, out, cx, Math.min(w * 0.4, 80), y + 270, 240, 120, 36, 13, on, true);
                double buttonY = y + 620;
                out.add(new Primitive.Circle(cx, buttonY, 38, Styles.TEST_BUTTON));
                out.add(text(cx, buttonY + 13, "T", 36, 700, Anchor.MIDDLE, "#1f2733"));
            }
            case RCBO -> {
                lever(s, out, x + w * 0.3, Math.min(w * 0.28, 70), y + 270, 240, 120, 36, 13, on, false);
                double rightX = x + w * 0.7;
                double buttonY = y + 340;
                out.add(new Primitive.Circle(rightX, buttonY, Math.min(34, w * 0.12), Styles.TEST_BUTTON));
                out.add(text(rightX, buttonY + 13, "T", 36, 700, Anchor.MIDDLE, "#1f2733"));
                out.add(text(rightX, y + 520, "\u0394", 44, 700, Anchor.MIDDLE, s.palette().partStrong()));
            }
            case VOLTAGE_RELAY -> voltageRelay(s, out, d, box, cx);
            case CONTACTOR -> {
                double winW = Math.min(w * 0.6, 110);
                double winY = y + 280;
                out.add(rect(cx - winW / 2, winY, winW, 90, 8, s.stateWindow(on)));
                out.add(text(cx, winY + 45 + 14, on ? "I" : "O", 40, 700, Anchor.MIDDLE, "#ffffff"));
                double coilW = Math.min(w * 0.5, 80);
                double coilY = y + 450;
                out.add(rect(cx - coilW / 2, coilY, coilW, 100, 0, s.symbol));
                out.add(new Primitive.Line(cx - coilW / 2, coilY + 100, cx + coilW / 2, coilY, s.symbol));
            }
            case IMPULSE_RELAY -> {
                double buttonR = Math.min(w * 0.28, 44);
                double buttonY = y + 360;
                double ledY = y + 480;
                out.add(new Primitive.Circle(cx, buttonY, buttonR, s.button));
                out.add(new Primitive.Circle(cx, buttonY, buttonR * 0.6, s.slot));
                out.add(new Primitive.Circle(cx, ledY, 16, s.stateWindow(on)));
                out.add(text(cx, ledY + 62, on ? "I" : "O", 30, 700, Anchor.MIDDLE, s.io(on)));
            }
        }
    }

    /** A slot with a lever (up = on), its I / O glyph and optionally the I / O marks left of the slot. */
    private static void lever(Styles s, List<Primitive> out, double cx, double slotW, double slotY, double slotH,
                              double leverH, double glyphSize, double glyphDy, boolean on, boolean ioMarks) {
        double leverY = on ? slotY : slotY + slotH - leverH;
        out.add(rect(cx - slotW / 2, slotY, slotW, slotH, 8, s.slot));
        out.add(rect(cx - slotW / 2 + 6, leverY + 4, slotW - 12, leverH - 8, 8, Styles.lever(on)));
        out.add(text(cx, leverY + leverH / 2 + glyphDy, on ? "I" : "O", glyphSize, 700, Anchor.MIDDLE, "#ffffff"));
        if (ioMarks) {
            out.add(text(cx - slotW / 2 - 20, slotY + 34, "I", 30, 700, Anchor.MIDDLE, s.io(on)));
            out.add(text(cx - slotW / 2 - 20, slotY + slotH - 8, "O", 30, 700, Anchor.MIDDLE, s.io(!on)));
        }
    }

    private static void voltageRelay(Styles s, List<Primitive> out, Device d, ElementBox box, double cx) {
        boolean on = d.on();
        double dispW = box.w() - 60;
        double dispX = box.x() + 30;
        double dispY = box.y() + 250;
        double dispH = 140;
        double size = Math.min(90, dispW / 2.1);
        out.add(rect(dispX, dispY, dispW, dispH, 8, Styles.DISPLAY_FILL));
        out.add(text(cx, dispY + dispH / 2 + size * 0.35, on ? "220" : "---", size, 700, Anchor.MIDDLE,
                on ? "#ff5a4d" : "#6b2f2c"));
        double[] ledDx = d.poles().size() >= 3 ? new double[] {-44, 0, 44} : new double[] {0};
        for (double dx : ledDx) {
            out.add(new Primitive.Circle(cx + dx, dispY + dispH + 50, 14, s.led(on)));
        }
        double btnW = Math.min(64, (dispW - 12) / 2);
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 2; col++) {
                out.add(rect(cx - btnW - 6 + col * (btnW + 12), box.y() + 530 + row * 70, btnW, 46, 23,
                        s.button));
            }
        }
    }
}
