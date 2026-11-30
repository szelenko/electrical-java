package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.wire;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.CableBox;
import app.electrical.core.geometry.CableKind;
import app.electrical.core.geometry.Layout;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Auto-route of wires from outer cable lines: through the gaps of the inner lines, never inside a box. */
class CableLeadTest {

    private static List<OutputCable> outputs(int count, IntUnaryOperator wires) {
        List<OutputCable> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int n = wires.applyAsInt(i);
            int base = 1000 + i * 10;
            int[] ids = IntStream.range(0, n).map(w -> base + w).toArray();
            out.add(outputCable(100 + i, ids));
        }
        return out;
    }

    private static List<InputCable> fourWire(int n) {
        return IntStream.range(0, n).mapToObj(i -> inputCable(200 + i, IntStream.range(0, 4).map(w -> 2000 + i * 10 + w).toArray()))
                .toList();
    }

    private static List<CableBox> boxes(Layout l, CableKind kind) {
        return l.cableBoxes().stream().filter(b -> b.kind() == kind).toList();
    }

    private static int lineOf(CableBox b) {
        return b.line();
    }

    /** True when the segment passes through the open interior of the box (touching the border is allowed). */
    private static boolean crosses(Pt a, Pt b, CableBox box) {
        int x0 = Math.min(a.x(), b.x());
        int x1 = Math.max(a.x(), b.x());
        int y0 = Math.min(a.y(), b.y());
        int y1 = Math.max(a.y(), b.y());
        return x1 > box.x() && x0 < box.x() + box.w() && y1 > box.y() && y0 < box.y() + box.h();
    }

    private static List<Pt> polyline(Layout layout, String wireId, app.electrical.core.model.PoleSide side) {
        Endpoint start = new Endpoint.CableWireRef(wireId);
        Endpoint end = new Endpoint.PoleTerminal(id(20), 0, side);
        List<Pt> bends = Routes.autoRouteFor(layout, wire(1, start, end)).orElseThrow();
        List<Pt> all = new ArrayList<>();
        all.add(Terminals.endpointPoint(layout, start).orElseThrow());
        all.addAll(bends);
        all.add(Terminals.endpointPoint(layout, end).orElseThrow());
        return all;
    }

    private static PanelContent scene(CableSide output, CableSide input, int count) {
        return new PanelContent(10, input, output, List.of(inputCable(1, 2)), outputs(count, i -> 4), List.of(), List.of(),
                List.of(rail(10, 100, dev(20, 4, 2, 2))), List.of());
    }

    static Stream<Arguments> wrapped() {
        return Stream.of(Arguments.of(CableSide.TOP, CableSide.LEFT, app.electrical.core.model.PoleSide.INPUT),
                Arguments.of(CableSide.BOTTOM, CableSide.TOP, app.electrical.core.model.PoleSide.OUTPUT),
                Arguments.of(CableSide.LEFT, CableSide.TOP, app.electrical.core.model.PoleSide.INPUT),
                Arguments.of(CableSide.RIGHT, CableSide.TOP, app.electrical.core.model.PoleSide.INPUT));
    }

    // 5 four-wire boxes fit one top/bottom line of 10 modules; 9 outputs -> 2 lines
    @ParameterizedTest(name = "{0} outputs: no route segment enters another cable box")
    @MethodSource("wrapped")
    void aRouteFromTheOuterLineNeverEntersAnotherCableBox(CableSide side, CableSide inputSide,
            app.electrical.core.model.PoleSide poleSide) {
        Layout layout = layout(scene(side, inputSide, 9));
        assertThat(boxes(layout, CableKind.OUTPUT).stream().map(CableBox::line).distinct().count()).isGreaterThanOrEqualTo(2);
        int checked = 0;
        for (CableBox own : boxes(layout, CableKind.OUTPUT)) {
            if (lineOf(own) != 0) {
                continue;
            }
            for (CableBox.WirePoint w : own.wires()) {
                List<Pt> pts = polyline(layout, w.id(), poleSide);
                for (int i = 0; i + 1 < pts.size(); i++) {
                    for (CableBox box : layout.cableBoxes()) {
                        if (box.id().equals(own.id())) {
                            continue;
                        }
                        assertThat(crosses(pts.get(i), pts.get(i + 1), box)).as("wire %s segment %d enters box %s", w.id(), i,
                                box.id()).isFalse();
                    }
                }
                checked++;
            }
        }
        assertThat(checked).isPositive();
    }

    @ParameterizedTest
    @MethodSource("sides")
    void theLeadOfAnOuterWireHasOrthogonalStepsAndEndsPastTheInnermostLine(CableSide side) {
        CableSide input = side == CableSide.TOP ? CableSide.LEFT : CableSide.TOP;
        Layout layout = layout(scene(side, input, 9));
        CableBox own = boxes(layout, CableKind.OUTPUT).stream().filter(b -> b.line() == 0).findFirst().orElseThrow();
        List<Pt> lead = AutoRoute.cableLead(layout, own.wires().get(0).id());
        assertThat(lead.size()).isGreaterThanOrEqualTo(3);
        List<Pt> all = new ArrayList<>(List.of(own.wires().get(0).pt()));
        all.addAll(lead);
        for (int i = 0; i + 1 < all.size(); i++) {
            assertThat(all.get(i).x() == all.get(i + 1).x() || all.get(i).y() == all.get(i + 1).y()).isTrue();
        }
    }

    static Stream<CableSide> sides() {
        return Stream.of(CableSide.values());
    }

    @Test
    void aWireOfTheInnerLineAndOfASingleLineSideHasNoLead() {
        Layout layout = layout(scene(CableSide.TOP, CableSide.LEFT, 9));
        CableBox inner = boxes(layout, CableKind.OUTPUT).stream().filter(b -> b.line() == 1).findFirst().orElseThrow();
        assertThat(AutoRoute.cableLead(layout, inner.wires().get(0).id())).isEmpty();
        Layout single = layout(scene(CableSide.TOP, CableSide.LEFT, 2));
        assertThat(AutoRoute.cableLead(single, boxes(single, CableKind.OUTPUT).get(0).wires().get(0).id())).isEmpty();
    }

    @Test
    void anUnknownCableWireIdHasNoLead() {
        assertThat(AutoRoute.cableLead(layout(scene(CableSide.TOP, CableSide.LEFT, 9)), id(999))).isEmpty();
    }

    @Test
    void aBottomInputWireCrossesTheOutputBandThroughItsGapsNeverThroughAnOutputBox() {
        Layout layout = layout(scene(CableSide.BOTTOM, CableSide.BOTTOM, 9));
        assertThat(boxes(layout, CableKind.OUTPUT).stream().mapToInt(CableBox::line).max().orElse(0)).isGreaterThanOrEqualTo(1);
        for (CableBox.WirePoint w : boxes(layout, CableKind.INPUT).stream().flatMap(b -> b.wires().stream()).toList()) {
            List<Pt> pts = polyline(layout, w.id(), app.electrical.core.model.PoleSide.OUTPUT);
            for (int i = 0; i + 1 < pts.size(); i++) {
                for (CableBox box : boxes(layout, CableKind.OUTPUT)) {
                    assertThat(crosses(pts.get(i), pts.get(i + 1), box)).as("segment %d enters %s", i, box.id()).isFalse();
                }
            }
        }
    }

    // ---- bottom inputs and outputs share the band ----

    @Test
    void inputsWrapAtHalfTheSheetAndOutputsStart200AfterThemOnEveryLine() {
        PanelContent c = new PanelContent(10, CableSide.BOTTOM, CableSide.BOTTOM, fourWire(4).stream()
                .map(cable -> new InputCable(cable.id(), "", 2300, 5000, 400, cable.wires().subList(0, 4))).toList(),
                List.of(), List.of(), List.of(), List.of(rail(10, 100, dev(20, 4, 2, 2))), List.of());
        PanelContent withOutputs = new PanelContent(10, CableSide.BOTTOM, CableSide.BOTTOM,
                IntStream.range(0, 4).mapToObj(i -> inputCable(200 + i, IntStream.range(0, 4).map(w -> 2000 + i * 10 + w).toArray()))
                        .toList(),
                outputs(8, i -> i < 7 ? 2 : 4), List.of(), List.of(), c.rails(), List.of());
        Layout layout = layout(withOutputs);
        List<CableBox> in = boxes(layout, CableKind.INPUT);
        assertThat(in.stream().map(b -> List.of(b.line(), b.x())).toList())
                .containsExactly(List.of(0, 50), List.of(0, 400), List.of(0, 750), List.of(1, 50));
        List<CableBox> out = boxes(layout, CableKind.OUTPUT);
        // before the right alignment: 1200, 1450, 1700 / 1200, 1450, 1700 / 1200, 1450; every line is then shifted so
        // that its last box ends at spanEnd 1950 (by 100, 100 and 250)
        assertThat(out.stream().map(b -> List.of(b.line(), b.x())).toList()).containsExactly(List.of(0, 1300),
                List.of(0, 1550), List.of(0, 1800), List.of(1, 1300), List.of(1, 1550), List.of(1, 1800),
                List.of(2, 1450), List.of(2, 1700));
        int y0 = in.get(0).y();
        assertThat(out.stream().map(CableBox::y).toList()).isEqualTo(out.stream().map(b -> y0 - b.line() * 400).toList());
        assertThat(in.get(3).y()).isEqualTo(y0 - 400);
        assertThat(layout.bandTop() + 3 * 250 + 2 * 150 - 250).isEqualTo(y0);
    }

    @Test
    void everyInputWireLeadsThroughTheGapsOfAllInnerLinesOfTheSideOutputsIncluded() {
        PanelContent c = new PanelContent(10, CableSide.BOTTOM, CableSide.BOTTOM, fourWire(4), outputs(8, i -> i < 7 ? 2 : 4),
                List.of(), List.of(), List.of(rail(10, 100, dev(20, 4, 2, 2))), List.of());
        Layout layout = layout(c);
        for (CableBox box : boxes(layout, CableKind.INPUT)) {
            for (CableBox.WirePoint w : box.wires()) {
                List<Pt> lead = AutoRoute.cableLead(layout, w.id());
                List<CableBox> inner = layout.cableBoxes().stream()
                        .filter(b -> b.side() == CableSide.BOTTOM && b.line() > box.line()).toList();
                assertThat(!lead.isEmpty()).isEqualTo(!inner.isEmpty());
                List<Pt> pts = new ArrayList<>(List.of(w.pt()));
                pts.addAll(lead);
                for (int i = 0; i + 1 < pts.size(); i++) {
                    for (CableBox other : inner) {
                        assertThat(crosses(pts.get(i), pts.get(i + 1), other)).isFalse();
                    }
                }
            }
        }
    }

    // ---- exact leads (hand-derived, tenths of a mm) ----

    // 10 modules: W0 = 200 + 1750 + 200 = 2150, inputLimit 1075; 4-wire inputs (250) at 50, 400, 750, the 4th would end
    // at 1350 and wraps to line 1 at x 50..300 (line 0 y 50..300, line 1 y 450..700)
    @Test
    void topAWrappedInputLineIsCrossedToTheRightOfItsBoxNeverAlongTheSheetEdge() {
        Layout layout = layout(new PanelContent(10, CableSide.TOP, CableSide.BOTTOM, fourWire(4), List.of(), List.of(),
                List.of(), List.of(), List.of()));
        List<CableBox> in = boxes(layout, CableKind.INPUT);
        assertThat(in.stream().map(b -> List.of(b.line(), b.x(), b.y())).toList()).containsExactly(List.of(0, 50, 50),
                List.of(0, 400, 50), List.of(0, 750, 50), List.of(1, 50, 450));
        CableBox.WirePoint wire = in.get(0).wires().get(0);
        assertThat(wire.pt()).isEqualTo(p(100, 300));
        // 100 lies inside the line-1 box [50, 300]; the candidate before it would be 50 - 50 = 0 < SHEET_INSET and is
        // not offered, so the nearest gap is past its end: 300 + 50 = 350
        assertThat(AutoRoute.cableLead(layout, wire.id())).containsExactly(p(100, 375), p(350, 375), p(350, 700));
        for (CableBox.WirePoint w : in.subList(0, 3).stream().flatMap(b -> b.wires().stream()).toList()) {
            for (Pt q : AutoRoute.cableLead(layout, w.id())) {
                assertThat(q.x()).isGreaterThanOrEqualTo(50);
            }
        }
    }

    @Test
    void bottomTheSameWrappedInputLineMirrored() {
        Layout layout = layout(new PanelContent(10, CableSide.BOTTOM, CableSide.TOP, fourWire(4), List.of(), List.of(),
                List.of(), List.of(), List.of()));
        // no rails, top empty: railsTop 600 = sideBottom, bottomRowY 750, bandTop 1150, depth 650:
        // line 0 y 1550..1800, line 1 y 1150..1400
        assertThat(layout.bandTop()).isEqualTo(1150);
        CableBox.WirePoint wire = boxes(layout, CableKind.INPUT).get(0).wires().get(0);
        assertThat(wire.pt()).isEqualTo(p(100, 1550));
        assertThat(AutoRoute.cableLead(layout, wire.id())).containsExactly(p(100, 1475), p(350, 1475), p(350, 1150));
    }

    // top outputs only (inputs on the bottom): zone = span [200, 1950]; o0 is 3 wires (200..400), then 2-wire boxes at
    // 500, 750, 1050, 1350, 1650; the 4-wire o6 wraps to line 1 at 200..450, the 2-wire o7 follows at 550..700
    private static Layout lineOneOverLineZero() {
        return layout(new PanelContent(10, CableSide.BOTTOM, CableSide.TOP, List.of(inputCable(1, 2, 3)),
                outputs(8, i -> i == 0 ? 3 : i == 6 ? 4 : 2), List.of(), List.of(), List.of(), List.of()));
    }

    @Test
    void aLineZeroOutputWireOverALineOneBoxTheScenario() {
        Layout layout = lineOneOverLineZero();
        List<CableBox> line1 = boxes(layout, CableKind.OUTPUT).stream().filter(b -> b.line() == 1).toList();
        assertThat(line1.stream().map(b -> List.of(b.x(), b.w())).toList()).containsExactly(List.of(200, 250), List.of(550, 150));
        CableBox first = boxes(layout, CableKind.OUTPUT).get(0);
        assertThat(List.of(first.x(), first.y(), first.w(), first.line())).containsExactly(200, 200, 200, 0);
        // line 0 wires of o0: x = 200 + 25 + 25 i + 25 = 250, 300, 350, on y 450
        assertThat(first.wires().stream().map(CableBox.WirePoint::pt).toList()).containsExactly(p(250, 450), p(300, 450),
                p(350, 450));
    }

    @Test
    void x350IsNearerTheCentreOfTheGapThanTheGapBeforeTheFirstBox() {
        Layout layout = lineOneOverLineZero();
        CableBox.WirePoint w = boxes(layout, CableKind.OUTPUT).get(0).wires().get(2);
        assertThat(AutoRoute.cableLead(layout, w.id())).containsExactly(p(350, 525), p(500, 525), p(500, 850));
    }

    @Test
    void x250IsNearerTheGapBeforeTheFirstBox() {
        Layout layout = lineOneOverLineZero();
        CableBox.WirePoint w = boxes(layout, CableKind.OUTPUT).get(0).wires().get(0);
        assertThat(AutoRoute.cableLead(layout, w.id())).containsExactly(p(250, 525), p(150, 525), p(150, 850));
    }

    @Test
    void aWireThatAlreadyHasRoomInAGapKeepsItsX() {
        Layout layout = lineOneOverLineZero();
        CableBox o2 = boxes(layout, CableKind.OUTPUT).get(2);
        assertThat(o2.x()).isEqualTo(750);
        assertThat(o2.wires().get(0).pt().x()).isEqualTo(800);
        assertThat(AutoRoute.cableLead(layout, o2.wires().get(0).id()).stream().map(Pt::x).toList()).containsExactly(800, 800);
    }

    // shared bottom band, 10 modules: inputs 50, 400, 750 (end 1000); zone [1200, 1950]; 2-wire outputs at 1200, 1450,
    // 1700 on line 0 and the fourth wraps to line 1 at 1200..1350; the right alignment to spanEnd 1950 then moves
    // line 0 by 100 (1300, 1550, 1800) and line 1 by 600 (1800..1950)
    private static Layout sharedBottom() {
        return layout(new PanelContent(10, CableSide.BOTTOM, CableSide.BOTTOM, fourWire(3), outputs(4, i -> 2), List.of(),
                List.of(), List.of(), List.of()));
    }

    @Test
    void sharedBottomBandTheScenario() {
        Layout layout = sharedBottom();
        assertThat(boxes(layout, CableKind.OUTPUT).stream().map(b -> List.of(b.line(), b.x(), b.y())).toList())
                .containsExactly(List.of(0, 1300, 1550), List.of(0, 1550, 1550), List.of(0, 1800, 1550), List.of(1, 1800, 1150));
    }

    @Test
    void anOutputWireUnderTheShiftedLineOneBoxJogsToTheGapBeforeIt() {
        Layout layout = sharedBottom();
        CableBox.WirePoint w = boxes(layout, CableKind.OUTPUT).get(2).wires().get(0);
        assertThat(w.pt()).isEqualTo(p(1850, 1550));
        // the line-1 box is [1800, 1950]: candidates 1800 - 50 = 1750 (100 away) and 1950 + 50 = 2000 (150 away)
        assertThat(AutoRoute.cableLead(layout, w.id())).containsExactly(p(1850, 1475), p(1750, 1475), p(1750, 1150));
    }

    @Test
    void aWireLeftOfTheShiftedLineOneBoxGoesStraightThrough() {
        Layout layout = sharedBottom();
        CableBox.WirePoint w = boxes(layout, CableKind.OUTPUT).get(1).wires().get(0);
        assertThat(w.pt()).isEqualTo(p(1600, 1550));
        assertThat(AutoRoute.cableLead(layout, w.id())).containsExactly(p(1600, 1475), p(1600, 1150));
    }

    @Test
    void anInputWireClearOfTheZoneGoesStraightThroughLineOneToo() {
        Layout layout = sharedBottom();
        CableBox.WirePoint w = boxes(layout, CableKind.INPUT).get(1).wires().get(0);
        assertThat(w.pt()).isEqualTo(p(450, 1550));
        assertThat(AutoRoute.cableLead(layout, w.id())).containsExactly(p(450, 1475), p(450, 1150));
    }

    // ---- worst case ----

    @Test
    void oneHundredOutputsOnAOneModuleRailStayWithinTheBendCaps() {
        PanelContent big = new PanelContent(1, CableSide.LEFT, CableSide.TOP, List.of(inputCable(1, 2, 3)),
                outputs(100, i -> (i % 4) + 1), List.of(), List.of(), List.of(rail(10, 100, dev(20, 0, 1, 1))), List.of());
        Layout layout = PanelLayout.compute(big);
        // the panel really is pathological: a 1-module span wraps nearly every box onto its own line
        assertThat(boxes(layout, CableKind.OUTPUT).stream().mapToInt(CableBox::line).max().orElse(0)).isGreaterThan(20);
        List<CableBox.WirePoint> sources = new ArrayList<>();
        boxes(layout, CableKind.OUTPUT).stream().filter(b -> b.line() == 0).forEach(b -> sources.addAll(b.wires()));
        boxes(layout, CableKind.INPUT).forEach(b -> sources.addAll(b.wires()));
        assertThat(sources).isNotEmpty();
        int total = 0;
        int worst = 0;
        for (CableBox.WirePoint w : sources) {
            int n = Routes.autoRouteFor(layout, wire(1, cw(Integer.parseInt(w.id().substring(24))), in(20, 0))).orElseThrow().size();
            worst = Math.max(worst, n);
            total += n;
        }
        assertThat(worst).as("bends of the worst wire").isLessThanOrEqualTo(Limits.MAX_BENDS_PER_WIRE);
        assertThat(total).isLessThanOrEqualTo(Limits.MAX_TOTAL_BENDS);
    }
}
