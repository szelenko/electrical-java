package app.electrical.core.geometry;

import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.WireColour;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Compact cable layout (layoutVersion 2) in tenths of a millimetre, ported from the web specs
 * {@code compactLayout.geometry.spec.ts}, {@code cableSides.geometry.spec.ts} and {@code geometry.spec.ts}
 * (hand-derived from panel-domain "Drawing geometry"). len(n) = 50 + 50 n; MARGIN 200, SHEET_INSET 50, box depth 250.
 */
class CompactLayoutTest {

    private static List<InputCable> inputs(int count, int wires) {
        return IntStream.range(0, count).mapToObj(i -> new InputCable(id(200 + i), "", 2300, 5000, 400,
                cableWires(2000 + i * 10, wires, WireColour.BROWN))).toList();
    }

    private static List<OutputCable> outputs(int count, int wires) {
        return IntStream.range(0, count).mapToObj(i -> new OutputCable(id(100 + i), "", "", OutputLoad.SOCKET,
                cableWires(1000 + i * 10, wires, WireColour.BLUE))).toList();
    }

    private static List<CableWire> cableWires(int first, int count, WireColour colour) {
        return IntStream.range(0, count).mapToObj(w -> new CableWire(id(first + w), colour)).toList();
    }

    private static Rail rail(int n, int spacingMm) {
        return new Rail(id(5000 + n), spacingMm * 10, List.of(), List.of(), List.of());
    }

    private static PanelContent panel(CableSide in, CableSide out, int railWidth, List<InputCable> inputs,
                                      List<OutputCable> outputs, Rail... rails) {
        return new PanelContent(railWidth, in, out, inputs, outputs, List.of(), List.of(), List.of(rails), List.of());
    }

    private static PanelContent panel(CableSide in, CableSide out, Rail... rails) {
        return panel(in, out, 24, inputs(1, 1), List.of(), rails);
    }

    private static List<CableBox> inputBoxes(Layout l) {
        return l.cableBoxes().stream().filter(b -> b.kind() == CableKind.INPUT).toList();
    }

    private static List<CableBox> outputBoxes(Layout l) {
        return l.cableBoxes().stream().filter(b -> b.kind() == CableKind.OUTPUT).toList();
    }

    private static CableBox box(Layout l, int cableId) {
        return l.cableBoxes().stream().filter(b -> b.id().equals(id(cableId))).findFirst().orElseThrow();
    }

    private static Pt wirePoint(Layout l, int wireId) {
        return l.cableWires().get(id(wireId)).pt();
    }

    private static List<List<Integer>> place(List<CableBox> boxes) {
        return boxes.stream().map(b -> List.of(b.x(), b.y(), b.line())).toList();
    }

    // ---- constants and basic formulas ----

    @Test
    void cableBoxLengthAndBandDepthFollowTheFormulas() {
        assertThat(Geometry.cableBoxLength(1)).isEqualTo(100);
        assertThat(Geometry.cableBoxLength(2)).isEqualTo(150);
        assertThat(Geometry.cableBoxLength(4)).isEqualTo(250);
        assertThat(Geometry.bandDepth(0)).isZero();
        assertThat(Geometry.bandDepth(1)).isEqualTo(250);
        assertThat(Geometry.bandDepth(2)).isEqualTo(650);
        assertThat(Geometry.bandDepth(3)).isEqualTo(1050);
    }

    @Test
    void theConstantsMatchTheDomainContract() {
        assertThat(new int[] {Geometry.MODULE, Geometry.MARGIN, Geometry.SHEET_INSET, Geometry.CABLE_BOX_H,
                Geometry.CABLE_PAD, Geometry.CABLE_PITCH, Geometry.CABLE_GAP, Geometry.CABLE_LINE_GAP,
                Geometry.IO_GAP, Geometry.CABLE_ROW_GAP, Geometry.RAIL_H, Geometry.ELEMENT_H, Geometry.ROW_BLOCK_H,
                Geometry.VBLOCK_PITCH, Geometry.VBLOCK_INSET, Geometry.BUSBAR_H, Geometry.STUB, Geometry.CABLE_ICON,
                Geometry.CABLE_LABEL_INSET})
                .containsExactly(175, 200, 50, 250, 25, 50, 100, 150, 200, 150, 350, 900, 250, 75, 25, 60, 100, 50, 15);
    }

    @Test
    void theTerminalXFormulaStaysInsideTheBodyAndGrowsStrictly() {
        // 1 module x 3 poles: 229, 288, 346 (web: "3 poles on a 1-module element at offset 0")
        assertThat(IntStream.range(0, 3).map(i -> Geometry.terminalX(0, 1, i, 3)).toArray()).containsExactly(29, 88, 146);
        // 120 terminals on 60 modules: pitch 87 or 88, strictly increasing, inside the body
        int[] xs = IntStream.range(0, 120).map(i -> Geometry.terminalX(0, 60, i, 120)).toArray();
        for (int i = 1; i < xs.length; i++) {
            assertThat(xs[i] - xs[i - 1]).isBetween(87, 88);
        }
        assertThat(xs[0]).isPositive();
        assertThat(xs[119]).isLessThan(60 * 175);
    }

    // ---- empty panel and no rails ----

    @Test
    void anEmptyPanelHasTheDefaultBands() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM));

        assertThat(l.topRowY()).isEqualTo(450);
        assertThat(l.railsTop()).isEqualTo(850);
        assertThat(l.width()).isEqualTo(2 * 200 + 24 * 175);
        assertThat(l.bottomRowY()).isEqualTo(1000);
        assertThat(l.height()).isEqualTo(1000 + 250 + 200);
        assertThat(l.rails()).isEmpty();
    }

    @Test
    void noRailsUseARailsAreaOfOneElementHeightForSideColumns() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 24, inputs(1, 1), outputs(1, 1)));

        assertThat(l.railsTop()).isEqualTo(850);
        assertThat(l.bottomRowY()).isEqualTo(1000);
        assertThat(l.bandTop()).isEqualTo(1400);
        assertThat(box(l, 100).y()).isEqualTo(1400);
        assertThat(l.height()).isEqualTo(1400 + 250 + 200);
    }

    @Test
    void railSpacingWithADecimalMillimetreAccumulatesInTenths() {
        Rail a = new Rail(id(5001), 1503, List.of(), List.of(), List.of());
        Rail b = new Rail(id(5002), 1503, List.of(), List.of(), List.of());
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, a, b));

        assertThat(l.rails()).extracting(RailBox::cy).containsExactly(850 + 1503, 850 + 3006);
    }

    // ---- inputs at SHEET_INSET ----

    @Test
    void topInputsStandAtTheSheetInsetWithWirePointsOnTheBottomEdge() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 24, inputs(1, 2), List.of(), rail(10, 150)));

        assertThat(box(l, 200)).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h, CableBox::line)
                .containsExactly(50, 50, 150, 250, 0);
        assertThat(wirePoint(l, 2000)).isEqualTo(new Pt(100, 300));
        assertThat(wirePoint(l, 2001)).isEqualTo(new Pt(150, 300));
        assertThat(List.of(l.railsLeft(), l.topRowY(), l.railsTop())).containsExactly(200, 450, 850);
        assertThat(List.of(l.bottomRowY(), l.height())).containsExactly(2950, 2950 + 250 + 200);
        assertThat(l.width()).isEqualTo(200 + 24 * 175 + 200);
    }

    @Test
    void leftInputsStandAtTheSheetInsetWithWirePointsOnTheRightEdge() {
        Layout l = PanelLayout.compute(panel(CableSide.LEFT, CableSide.BOTTOM, 24, inputs(1, 2), List.of(), rail(10, 150)));

        assertThat(box(l, 200)).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h, CableBox::side)
                .containsExactly(50, 50, 250, 150, CableSide.LEFT);
        assertThat(wirePoint(l, 2000)).isEqualTo(new Pt(300, 100));
        assertThat(wirePoint(l, 2001)).isEqualTo(new Pt(300, 150));
        assertThat(List.of(l.railsLeft(), l.topRowY(), l.railsTop())).containsExactly(450, 200, 600);
        assertThat(l.width()).isEqualTo(450 + 24 * 175 + 200);
    }

    @Test
    void rightInputsEndExactlyFiveMillimetresFromTheSheetEdge() {
        Layout l = PanelLayout.compute(panel(CableSide.RIGHT, CableSide.BOTTOM, 24, inputs(1, 2), List.of(), rail(10, 150)));

        CableBox b = box(l, 200);
        assertThat(b).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h).containsExactly(4550, 50, 250, 150);
        assertThat(wirePoint(l, 2000)).isEqualTo(new Pt(4550, 100));
        assertThat(l.width()).isEqualTo(4400 + 150 + 250 + 50);
        assertThat(l.width() - (b.x() + b.w())).isEqualTo(Geometry.SHEET_INSET);
    }

    @Test
    void bottomInputsLieBelowTheBottomRowWithWirePointsOnTheTopEdge() {
        Layout l = PanelLayout.compute(panel(CableSide.BOTTOM, CableSide.TOP, 24, inputs(1, 2), List.of(), rail(10, 150)));

        assertThat(List.of(l.topRowY(), l.railsTop(), l.bottomRowY())).containsExactly(200, 600, 2700);
        assertThat(l.bandTop()).isEqualTo(2700 + 250 + 150);
        CableBox b = box(l, 200);
        assertThat(b).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h).containsExactly(50, 3100, 150, 250);
        assertThat(wirePoint(l, 2000)).isEqualTo(new Pt(100, 3100));
        assertThat(l.height()).isEqualTo(3100 + 250 + 50);
        assertThat(l.height() - (b.y() + b.h())).isEqualTo(Geometry.SHEET_INSET);
    }

    // ---- input wrapping at half the sheet ----

    @Test
    void severalTopInputsWrapAtHalfTheSheetWidthWithoutWideningIt() {
        // 10 modules: W0 = 2150, limit 1075; 4-wire boxes (250): 50..300, 400..650, 750..1000 fit, a 4th would end at 1350
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 10, inputs(8, 4), List.of(), rail(10, 150)));

        assertThat(inputBoxes(l)).extracting(CableBox::x, CableBox::line).containsExactly(
                org.assertj.core.groups.Tuple.tuple(50, 0), org.assertj.core.groups.Tuple.tuple(400, 0),
                org.assertj.core.groups.Tuple.tuple(750, 0), org.assertj.core.groups.Tuple.tuple(50, 1),
                org.assertj.core.groups.Tuple.tuple(400, 1), org.assertj.core.groups.Tuple.tuple(750, 1),
                org.assertj.core.groups.Tuple.tuple(50, 2), org.assertj.core.groups.Tuple.tuple(400, 2));
        assertThat(l.width()).isEqualTo(200 + 1750 + 200);
    }

    @Test
    void anInputEndingExactlyAtTheLimitStaysAndOneGridStepPastItWraps() {
        // 8 modules: W0 = 1800, limit 900
        PanelContent exact = panelWithInputWires(8, 4, 3, 3);
        assertThat(inputBoxes(PanelLayout.compute(exact))).extracting(CableBox::x, b -> b.x() + b.w(), CableBox::line)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(50, 300, 0),
                        org.assertj.core.groups.Tuple.tuple(400, 600, 0),
                        org.assertj.core.groups.Tuple.tuple(700, 900, 0));
        PanelContent past = panelWithInputWires(8, 4, 4, 3);
        assertThat(inputBoxes(PanelLayout.compute(past))).extracting(CableBox::x, CableBox::line).containsExactly(
                org.assertj.core.groups.Tuple.tuple(50, 0), org.assertj.core.groups.Tuple.tuple(400, 0),
                org.assertj.core.groups.Tuple.tuple(50, 1));
    }

    private static PanelContent panelWithInputWires(int railWidth, int... wires) {
        List<InputCable> list = IntStream.range(0, wires.length).mapToObj(i -> new InputCable(id(200 + i), "", 2300, 5000,
                400, cableWires(2000 + i * 10, wires[i], WireColour.BROWN))).toList();
        return panel(CableSide.TOP, CableSide.BOTTOM, railWidth, list, List.of());
    }

    @Test
    void anInputLongerThanTheLimitSitsAloneOnItsLine() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 1, inputs(2, 4), List.of()));

        assertThat(inputBoxes(l)).extracting(CableBox::x, CableBox::line)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(50, 0), org.assertj.core.groups.Tuple.tuple(50, 1));
    }

    @Test
    void theInputLimitIncludesTheRightBandOfOutputs() {
        // 10 modules, three 4-wire outputs on the right wrap to 2 lines: D_right 600, W0 = 1950 + 150 + 600 + 200 = 2900, limit 1450
        Layout five = PanelLayout.compute(panel(CableSide.TOP, CableSide.RIGHT, 10, inputs(5, 3), outputs(3, 4)));
        assertThat(outputBoxes(five)).extracting(CableBox::line).containsOnly(0, 1);
        assertThat(five.width()).isEqualTo(2950);
        assertThat(inputBoxes(five)).extracting(CableBox::x).containsExactly(50, 350, 650, 950, 1250);
        assertThat(inputBoxes(five)).extracting(CableBox::line).containsOnly(0);
        assertThat(inputBoxes(five).get(4).x() + inputBoxes(five).get(4).w()).isEqualTo(1450);

        Layout six = PanelLayout.compute(panel(CableSide.TOP, CableSide.RIGHT, 10, inputs(6, 3), outputs(3, 4)));
        assertThat(inputBoxes(six)).extracting(CableBox::line).containsExactly(0, 0, 0, 0, 0, 1);
        assertThat(inputBoxes(six).get(5).x()).isEqualTo(50);
    }

    // ---- output zone ----

    @Test
    void whenTheZoneStartIsPastTheSpanEveryOutputSitsAloneOneLineEach() {
        // 1 module: span [200, 375]; the input ends at 200, zoneStart 400 > 375
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 1, inputs(1, 2), outputs(2, 1)));

        assertThat(inputBoxes(l)).extracting(CableBox::x, CableBox::line)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(50, 0));
        assertThat(outputBoxes(l)).extracting(CableBox::x, CableBox::line)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(400, 0), org.assertj.core.groups.Tuple.tuple(400, 1));
        assertThat(l.width()).isEqualTo(700);
    }

    @Test
    void outputsOnTheBottomFormABandBelowTheBottomRow() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 24, inputs(1, 1), outputs(1, 1), rail(10, 150)));

        assertThat(l.bottomRowY()).isEqualTo(2950);
        assertThat(l.bandTop()).isEqualTo(3350);
        assertThat(box(l, 100)).extracting(CableBox::x, CableBox::y, CableBox::w, CableBox::h)
                .containsExactly(200, 3350, 100, 250);
        assertThat(wirePoint(l, 1000)).isEqualTo(new Pt(250, 3350));
        assertThat(l.height()).isEqualTo(3350 + 250 + 200);
    }

    @Test
    void inputsAndOutputsOnTheBottomShareLineZeroOutputsRightAligned() {
        Layout l = PanelLayout.compute(panel(CableSide.BOTTOM, CableSide.BOTTOM, 24, inputs(1, 2), outputs(1, 1), rail(10, 150)));

        assertThat(l.railsTop()).isEqualTo(600);
        assertThat(l.bottomRowY()).isEqualTo(2700);
        assertThat(l.bandTop()).isEqualTo(3100);
        assertThat(box(l, 200)).extracting(CableBox::x, CableBox::y, CableBox::line).containsExactly(50, 3100, 0);
        assertThat(box(l, 100)).extracting(CableBox::x, CableBox::y, CableBox::line).containsExactly(4300, 3100, 0);
        assertThat(l.height()).isEqualTo(3100 + 250 + 50);
    }

    @Test
    void aWrappedBottomBandPutsLineZeroOutermostAndLineOneInwards() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 10, inputs(1, 1), outputs(6, 4)));

        assertThat(outputBoxes(l)).extracting(CableBox::x).containsExactly(200, 550, 900, 1250, 1600, 200);
        assertThat(outputBoxes(l)).extracting(CableBox::line).containsExactly(0, 0, 0, 0, 0, 1);
        assertThat(l.bottomRowY()).isEqualTo(1000);
        assertThat(l.bandTop()).isEqualTo(1400);
        assertThat(box(l, 100).y()).isEqualTo(1400 + 650 - 250);
        assertThat(box(l, 105).y()).isEqualTo(1400);
        assertThat(wirePoint(l, 1050)).isEqualTo(new Pt(250, 1400));
        assertThat(l.height()).isEqualTo(1400 + 650 + 200);
    }

    @Test
    void topOutputsSharingASideWrapInTheZoneAndAreRightAlignedPerLine() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 10, inputs(1, 2), outputs(6, 4)));

        assertThat(place(outputBoxes(l))).containsExactly(List.of(650, 50, 0), List.of(1000, 50, 0),
                List.of(1350, 50, 0), List.of(1700, 50, 0), List.of(1350, 450, 1), List.of(1700, 450, 1));
        assertThat(List.of(l.topRowY(), l.railsTop())).containsExactly(850, 1250);
        assertThat(wirePoint(l, 1050)).isEqualTo(new Pt(1750, 700));
        assertThat(wirePoint(l, 1000)).isEqualTo(new Pt(700, 300));
    }

    @ParameterizedTest
    @EnumSource(value = CableSide.class, names = {"TOP", "BOTTOM"})
    void everyOutputLineOnASharedSideEndsAtTheRailEndInListOrder(CableSide side) {
        List<OutputCable> outs = IntStream.range(0, 16).mapToObj(i -> new OutputCable(id(100 + i), "", "",
                OutputLoad.SOCKET, cableWires(1000 + i * 10, 1 + i % 4, WireColour.BLUE))).toList();
        Layout l = PanelLayout.compute(panel(side, side, 10, inputs(1, 2), outs));

        List<CableBox> boxes = outputBoxes(l);
        List<Integer> lines = boxes.stream().map(CableBox::line).distinct().toList();
        assertThat(lines.size()).isGreaterThanOrEqualTo(3);
        for (int line : lines) {
            List<CableBox> onLine = boxes.stream().filter(b -> b.line() == line).toList();
            assertThat(onLine.stream().mapToInt(b -> b.x() + b.w()).max().orElseThrow()).isEqualTo(l.railsLeft() + 10 * 175);
            for (int i = 1; i < onLine.size(); i++) {
                assertThat(onLine.get(i).x()).isEqualTo(onLine.get(i - 1).x() + onLine.get(i - 1).w() + 100);
            }
        }
        assertThat(boxes).extracting(CableBox::index).containsExactlyElementsOf(IntStream.range(0, 16).boxed().toList());
        assertThat(boxes).extracting(CableBox::line).isSorted();
        assertThat(boxes).allSatisfy(b -> assertThat(b.x()).isGreaterThanOrEqualTo(400));
    }

    @Test
    void aLoneOverLongOutputBoxIsNotShiftedAndRunsPastTheRailEnd() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 1, inputs(1, 2), outputs(1, 4)));

        assertThat(box(l, 100)).extracting(CableBox::x, CableBox::line).containsExactly(400, 0);
        assertThat(l.width()).isGreaterThanOrEqualTo(400 + 250 + 200);
    }

    @Test
    void outputsAloneOnTheirSideStayLeftAlignedAtTheRailStart() {
        Layout bottom = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 10, inputs(1, 1), outputs(3, 2)));
        Layout top = PanelLayout.compute(panel(CableSide.BOTTOM, CableSide.TOP, 10, inputs(1, 1), outputs(3, 2)));

        assertThat(outputBoxes(bottom)).extracting(CableBox::x).containsExactly(200, 450, 700);
        assertThat(outputBoxes(top)).extracting(CableBox::x).containsExactly(200, 450, 700);
    }

    @Test
    void wideTopInputsWrapAndOutputsUseTheZoneAfterTheWidestInputLine() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 4, inputs(4, 4), outputs(2, 1)));

        assertThat(place(inputBoxes(l))).containsExactly(List.of(50, 50, 0), List.of(50, 450, 1), List.of(50, 850, 2),
                List.of(50, 1250, 3));
        assertThat(place(outputBoxes(l))).containsExactly(List.of(600, 50, 0), List.of(800, 50, 0));
    }

    @Test
    void noOutputBoxOverlapsTheInputsZoneOnAnyLineAndNoneRunsPastTheRailEnd() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 10, inputs(3, 2), outputs(30, 1)));

        int inputsEnd = inputBoxes(l).stream().mapToInt(b -> b.x() + b.w()).max().orElseThrow();
        assertThat(inputsEnd).isEqualTo(700);
        assertThat(outputBoxes(l).stream().mapToInt(CableBox::line).max().orElseThrow()).isGreaterThan(1);
        assertThat(outputBoxes(l)).allSatisfy(b -> {
            assertThat(b.x()).isGreaterThanOrEqualTo(inputsEnd + 200);
            assertThat(b.x() + b.w()).isLessThanOrEqualTo(l.railsLeft() + 10 * 175);
        });
    }

    @Test
    void aSingleOverLongTopBoxSitsAloneAndTheNextOneStartsTheNextLine() {
        Layout l = PanelLayout.compute(panel(CableSide.LEFT, CableSide.TOP, 1, inputs(1, 2), outputs(2, 4)));

        assertThat(l.railsLeft()).isEqualTo(450);
        assertThat(place(outputBoxes(l))).containsExactly(List.of(450, 200, 0), List.of(450, 600, 1));
        assertThat(l.width()).isEqualTo(700 + 200);
    }

    // ---- left / right columns ----

    @Test
    void leftOutputsWrapWithinTheRailsHeightAndTheBandMovesTheRailsInwards() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.LEFT, 24, inputs(1, 1), outputs(3, 4)));

        assertThat(l.railsTop()).isEqualTo(850);
        assertThat(place(outputBoxes(l))).containsExactly(List.of(200, 850, 0), List.of(200, 1200, 0), List.of(600, 850, 1));
        assertThat(l.railsLeft()).isEqualTo(1000);
        assertThat(wirePoint(l, 1000)).isEqualTo(new Pt(450, 900));
        assertThat(wirePoint(l, 1020)).isEqualTo(new Pt(850, 900));
    }

    @Test
    void leftOutputsSharingTheSideStartBelowTheInputs() {
        Layout a = PanelLayout.compute(panel(CableSide.LEFT, CableSide.LEFT, 24, inputs(1, 2), outputs(1, 1)));
        assertThat(a.railsTop()).isEqualTo(600);
        assertThat(box(a, 100)).extracting(CableBox::x, CableBox::y, CableBox::line).containsExactly(50, 300, 0);

        Layout b = PanelLayout.compute(panel(CableSide.LEFT, CableSide.LEFT, 24, inputs(6, 2), outputs(1, 1)));
        assertThat(box(b, 100)).extracting(CableBox::y, CableBox::line, CableBox::x).containsExactly(50, 1, 50 + 250 + 150);

        Layout c = PanelLayout.compute(panel(CableSide.LEFT, CableSide.LEFT, 24, inputs(2, 4), outputs(1, 1)));
        assertThat(box(c, 100)).extracting(CableBox::y, CableBox::line).containsExactly(750, 0);
    }

    @Test
    void rightOutputsWrapWithinTheRailsHeightAndLineZeroIsTheOutermost() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.RIGHT, 10, inputs(1, 1), outputs(5, 4), rail(10, 100)));

        assertThat(place(outputBoxes(l))).containsExactly(List.of(2500, 850, 0), List.of(2500, 1200, 0),
                List.of(2500, 1550, 0), List.of(2500, 1900, 0), List.of(2100, 850, 1));
        assertThat(l.width()).isEqualTo(2950);
        assertThat(wirePoint(l, 1040)).isEqualTo(new Pt(2100, 900));
        assertThat(l.bottomRowY()).isEqualTo(2450);
    }

    @Test
    void rightInputsSharingTheSideLeaveTheOutputsToTheInnerLine() {
        Layout l = PanelLayout.compute(panel(CableSide.RIGHT, CableSide.RIGHT, 24, inputs(6, 2), outputs(1, 1)));

        assertThat(l.railsTop()).isEqualTo(600);
        assertThat(box(l, 100)).extracting(CableBox::y, CableBox::line, CableBox::x).containsExactly(50, 1, 4400 + 150);
        assertThat(box(l, 200).x()).isEqualTo(4400 + 150 + 400);
    }

    @Test
    void aWrappedRightBandAddsItsLinesToTheWidth() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.RIGHT, 10, inputs(1, 1), outputs(3, 4)));

        assertThat(outputBoxes(l)).extracting(CableBox::line).containsOnly(0, 1);
        assertThat(l.width()).isEqualTo(200 + 1750 + 150 + Geometry.bandDepth(2) + 200);
    }

    @Test
    void threeOutputLinesOnTopMoveTheTopRowAndTheRailsBy1050() {
        Layout l = PanelLayout.compute(panel(CableSide.BOTTOM, CableSide.TOP, 10, inputs(1, 2), outputs(11, 4)));

        assertThat(outputBoxes(l)).extracting(CableBox::line).containsExactly(0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 2);
        assertThat(outputBoxes(l)).extracting(CableBox::y)
                .containsExactly(200, 200, 200, 200, 200, 600, 600, 600, 600, 600, 1000);
        assertThat(l.topRowY()).isEqualTo(200 + 3 * 250 + 2 * 150 + 150);
        assertThat(l.railsTop()).isEqualTo(1400 + 250 + 150);
    }

    @ParameterizedTest
    @CsvSource({"LEFT,RIGHT", "RIGHT,LEFT"})
    void leftRightOutputsStartLevelWithTheInputsAtTheSheetInset(CableSide in, CableSide out) {
        Layout l = PanelLayout.compute(panel(in, out, 10, inputs(1, 1), outputs(3, 4)));

        assertThat(l.railsTop()).isEqualTo(600);
        assertThat(outputBoxes(l)).extracting(CableBox::y).containsExactly(50, 400, 750);
        assertThat(outputBoxes(l)).extracting(CableBox::line).containsOnly(0);
        assertThat(inputBoxes(l).get(0).y()).isEqualTo(50);
        assertThat(wirePoint(l, 1000).y()).isEqualTo(100);
    }

    @Test
    void aTopSideWithCablesKeepsTheOutputSpanStartAtTheRailsTop() {
        Layout right = PanelLayout.compute(panel(CableSide.TOP, CableSide.RIGHT, 10, inputs(1, 1), outputs(2, 4)));
        assertThat(right.railsTop()).isEqualTo(850);
        assertThat(outputBoxes(right)).extracting(CableBox::y).containsExactly(850, 1200);

        Layout both = PanelLayout.compute(panel(CableSide.LEFT, CableSide.RIGHT, 10, inputs(1, 1), outputs(1, 1)));
        assertThat(outputBoxes(both).get(0).y()).isEqualTo(50);
    }

    @Test
    void outputsNeverExtendBelowTheRailsBottomAndWrapInstead() {
        Layout l = PanelLayout.compute(panel(CableSide.LEFT, CableSide.RIGHT, 10, inputs(1, 1), outputs(12, 4), rail(10, 100)));

        int railsBottom = l.rails().get(0).cy() + 450;
        assertThat(railsBottom).isEqualTo(2050);
        assertThat(outputBoxes(l).stream().mapToInt(b -> b.y() + b.h()).max().orElseThrow()).isLessThanOrEqualTo(railsBottom);
        assertThat(outputBoxes(l).stream().filter(b -> b.line() == 0)).hasSize(6);
        assertThat(outputBoxes(l).stream().mapToInt(CableBox::line).max().orElseThrow()).isEqualTo(1);
    }

    @Test
    void theSpanStartAtTheSheetInsetDoesNotDependOnTheTopBand() {
        Layout l = PanelLayout.compute(panel(CableSide.LEFT, CableSide.RIGHT, 10, inputs(1, 1), outputs(5, 4)));

        assertThat(outputBoxes(l).stream().filter(b -> b.line() == 0)).hasSize(4);
        assertThat(l.width()).isEqualTo(l.railsLeft() + 10 * 175 + 150 + Geometry.bandDepth(2) + 200);
    }

    // ---- both kinds on one side, mirrored, empty kinds ----

    @Test
    void bothKindsOnTheTopShareOneRowInputsFirstWithOwnCaptionNumbers() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 60, inputs(2, 1), outputs(2, 1)));

        assertThat(inputBoxes(l)).extracting(CableBox::index).containsExactly(0, 1);
        assertThat(outputBoxes(l)).extracting(CableBox::index).containsExactly(0, 1);
        assertThat(l.cableBoxes()).extracting(CableBox::y).containsOnly(50);
        assertThat(l.cableBoxes()).extracting(CableBox::line).containsOnly(0);
    }

    @Test
    void anAbsentKindTakesNoSpace() {
        Layout without = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 24, inputs(1, 2), List.of(), rail(10, 150)));
        Layout same = PanelLayout.compute(panel(CableSide.TOP, CableSide.TOP, 24, inputs(1, 2), List.of(), rail(10, 150)));
        Layout left = PanelLayout.compute(panel(CableSide.TOP, CableSide.LEFT, 24, inputs(1, 2), List.of(), rail(10, 150)));

        assertThat(same.railsLeft()).isEqualTo(without.railsLeft());
        assertThat(left.railsLeft()).isEqualTo(without.railsLeft());
        assertThat(same.height()).isEqualTo(without.height());
        assertThat(left.width()).isEqualTo(without.width());
    }

    @Test
    void aSideColumnTallerThanTheRailsPushesTheBottomRowDown() {
        // 12 four-wire inputs on the left (never wrapped): column 50 + 12 * 250 + 11 * 100
        List<InputCable> many = inputs(12, 4);
        Layout l = PanelLayout.compute(panel(CableSide.LEFT, CableSide.BOTTOM, 24, many, List.of(), rail(10, 150)));

        int columnBottom = 50 + 12 * 250 + 11 * 100;
        assertThat(l.bottomRowY()).isEqualTo(columnBottom + 150);
    }

    @Test
    void whenTheRailsAreLowerThanTheColumnTheRailsDecide() {
        Layout l = PanelLayout.compute(panel(CableSide.LEFT, CableSide.BOTTOM, 24, inputs(1, 2), List.of(), rail(10, 150)));

        assertThat(l.bottomRowY()).isEqualTo(l.rails().get(0).cy() + 450 + 150);
    }

    @Test
    void everyDerivedCoordinateForEverySideCombinationIsOnTheGrid() {
        for (CableSide in : CableSide.values()) {
            for (CableSide out : CableSide.values()) {
                Layout l = PanelLayout.compute(panel(in, out, 17, inputs(3, 3), outputs(9, 2), rail(10, 123)));
                assertThat(l.width()).isPositive();
                assertThat(l.height()).isPositive();
                for (CableBox b : l.cableBoxes()) {
                    assertThat(b.w()).isPositive();
                    assertThat(b.h()).isPositive();
                    assertThat(b.x()).isGreaterThanOrEqualTo(0);
                    assertThat(b.y()).isGreaterThanOrEqualTo(0);
                    assertThat(b.x() + b.w()).isLessThanOrEqualTo(l.width() + 400);
                }
                assertThat(l.cableWires()).hasSize(3 * 3 + 9 * 2);
            }
        }
    }

    // ---- sheet size ----

    @Test
    void aRightInputColumnAddsAGapAndABoxWidthAndKeepsTheInsetOnEveryBox() {
        Layout l = PanelLayout.compute(panel(CableSide.RIGHT, CableSide.BOTTOM, 24, inputs(2, 1), List.of()));

        assertThat(l.width()).isEqualTo(200 + 4200 + 150 + 250 + 50);
        assertThat(inputBoxes(l)).allSatisfy(b -> assertThat(l.width() - (b.x() + b.w())).isEqualTo(50));
    }

    @Test
    void aTopBandOfOutputsStaysWithinTheRails() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 4, inputs(1, 1), outputs(1, 1)));

        assertThat(l.width()).isEqualTo(200 + 700 + 200);
    }

    @Test
    void manyInputsWrapAtHalfTheSheetInsteadOfExtendingIt() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 4, inputs(5, 4), List.of()));

        assertThat(l.width()).isEqualTo(200 + 700 + 200);
        assertThat(inputBoxes(l).stream().map(CableBox::line).distinct()).hasSize(5);
    }

    @Test
    void aRailWiderThanSixtyModulesWidensTheDrawing() {
        Layout l = PanelLayout.compute(panel(CableSide.TOP, CableSide.BOTTOM, 70, inputs(1, 1), List.of()));

        assertThat(l.width()).isEqualTo(200 + 70 * 175 + 200);
    }
}
