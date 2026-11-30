package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rowBlock;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.withRows;
import static app.electrical.core.editor.EditorFixtures.withSides;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Layout;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Placement rules: fit, overlap, snapping, nearest and first free slots, width rules, rows, rail width. */
class PlacementTest {

    /** 12 modules; E1 [0,2), E2 [4,7), block [8,10). Free: 2-3, 7, 10-11. */
    private static final Rail R12 = rail(10, 150, List.of(dev(20, 0, 2, 2), dev(21, 4, 3, 2)),
            List.of(new TerminalBlock(id(40), 8, 2, 2, app.electrical.core.model.ItemColour.DEFAULT, "")), List.of());

    @Test
    void rightmostEndIsTheLargestOffsetPlusWidthAndZeroForAnEmptyRail() {
        assertThat(Placement.rightmostEnd(R12)).isEqualTo(10);
        assertThat(Placement.rightmostEnd(rail(1, 150))).isZero();
    }

    static Stream<Arguments> placements() {
        return Stream.of(
                Arguments.of("fits in a free gap", null, 2, 2, null),
                Arguments.of("fills a single free module", null, 7, 1, null),
                Arguments.of("fits at the rail end", null, 10, 2, null),
                Arguments.of("moving an item onto its own slot ignores itself", id(20), 1, 2, null),
                Arguments.of("rejects overlap with the next element", null, 2, 3, Rejection.OVERLAP),
                Arguments.of("rejects overlap with a block", null, 9, 1, Rejection.OVERLAP),
                Arguments.of("rejects overlap with the left neighbour", null, 1, 1, Rejection.OVERLAP),
                Arguments.of("rejects an item swallowing an element", null, 3, 6, Rejection.OVERLAP),
                Arguments.of("rejects an item past the rail end", null, 11, 2, Rejection.OUT_OF_RAIL),
                Arguments.of("rejects an item exactly one module too wide", null, 10, 3, Rejection.OUT_OF_RAIL),
                Arguments.of("rejects a negative offset", null, -1, 1, Rejection.NEGATIVE_OFFSET),
                Arguments.of("rejects width 0", null, 2, 0, Rejection.INVALID_SIZE),
                Arguments.of("an item cannot grow over another even when ignoring itself", id(20), 0, 5,
                        Rejection.OVERLAP));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("placements")
    void checkPlacement(String name, String ignore, int offset, int width, Rejection expected) {
        assertThat(Placement.checkPlacement(R12, 12, ignore, offset, width)).isEqualTo(Optional.ofNullable(expected));
    }

    @Test
    void checkPlacementReportsInvalidSizeBeforeNegativeOffsetBeforeOutOfRail() {
        assertThat(Placement.checkPlacement(R12, 12, null, -5, 0)).contains(Rejection.INVALID_SIZE);
        assertThat(Placement.checkPlacement(R12, 12, null, -1, 20)).contains(Rejection.NEGATIVE_OFFSET);
    }

    @Test
    void checkPlacementWithoutAnIgnoredIdIsTheSameAsWithNull() {
        assertThat(Placement.checkPlacement(R12, 12, 2, 2)).isEmpty();
        assertThat(Placement.checkPlacement(R12, 12, 1, 2)).contains(Rejection.OVERLAP);
    }

    // ---- snapOffset ----

    static Stream<Arguments> snaps() {
        return Stream.of(Arguments.of(200, 0), Arguments.of(287, 0), Arguments.of(288, 1), Arguments.of(375, 1),
                Arguments.of(1075, 5), Arguments.of(10700, 60), Arguments.of(100, -1), Arguments.of(0, -1));
    }

    @ParameterizedTest(name = "x={0} -> {1}")
    @MethodSource("snaps")
    void snapOffsetRoundsHalfUpToAWholeModuleAndDoesNotClamp(int x, int offset) {
        assertThat(Placement.snapOffset(layout(content()), x)).isEqualTo(offset);
    }

    @Test
    void snapOffsetFollowsALayoutWithInputCablesOnTheLeft() {
        Layout left = layout(withSides(content(), CableSide.LEFT, CableSide.BOTTOM));
        assertThat(left.railsLeft()).isEqualTo(450); // SHEET_INSET + one-line column + CABLE_ROW_GAP
        assertThat(Placement.snapOffset(left, left.railsLeft() + 3 * 175)).isEqualTo(3);
        assertThat(Placement.snapOffset(left, left.railsLeft() + 87)).isZero();
        assertThat(Placement.snapOffset(left, left.railsLeft() + 88)).isEqualTo(1);
        assertThat(Placement.snapOffset(left, 200)).isEqualTo(-1);
    }

    // ---- nearest / first free ----

    static Stream<Arguments> nearest() {
        return Stream.of(
                Arguments.of("exact free spot", 2, 1, 2),
                Arguments.of("tie between two spots takes the left one", 5, 1, 3),
                Arguments.of("nearest to the right", 6, 1, 7),
                Arguments.of("inside the free tail", 11, 1, 11),
                Arguments.of("wanted past the rail end clamps to the last free spot", 40, 1, 11),
                Arguments.of("wanted negative clamps to the first free spot", -7, 1, 2),
                Arguments.of("two modules wide: only 2 and 10 fit", 7, 2, 10));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nearest")
    void nearestFreeOffset(String name, int wanted, int width, int expected) {
        assertThat(Placement.nearestFreeOffset(R12, 12, null, wanted, width)).hasValue(expected);
    }

    @Test
    void nearestFreeOffsetIsEmptyWhenNothingOfThatWidthFits() {
        assertThat(Placement.nearestFreeOffset(R12, 12, null, 0, 3)).isEmpty();
        assertThat(Placement.nearestFreeOffset(R12, 12, null, 0, 13)).isEmpty();
    }

    @Test
    void nearestFreeOffsetIgnoresTheMovingItselfOnly() {
        assertThat(Placement.nearestFreeOffset(R12, 12, id(21), 8, 3)).hasValue(5);
    }

    @Test
    void firstFreeOffsetScansFromTheLeft() {
        assertThat(Placement.firstFreeOffset(R12, 12, 1)).hasValue(2);
        assertThat(Placement.firstFreeOffset(R12, 12, 2)).hasValue(2);
        assertThat(Placement.firstFreeOffset(R12, 12, 3)).isEmpty();
        assertThat(Placement.firstFreeOffset(rail(1, 150), 12, 12)).hasValue(0);
        assertThat(Placement.firstFreeOffset(rail(1, 150), 12, 13)).isEmpty();
    }

    // ---- railAtY ----

    static Stream<Arguments> bands() {
        return Stream.of(Arguments.of(2350, 0), Arguments.of(1900, 0), Arguments.of(2800, 0), Arguments.of(3350, 1),
                Arguments.of(2900, 1), Arguments.of(3800, 1), Arguments.of(1899, -1), Arguments.of(2801, -1),
                Arguments.of(2899, -1), Arguments.of(3801, -1), Arguments.of(0, -1));
    }

    @ParameterizedTest(name = "y={0} -> {1}")
    @MethodSource("bands")
    void railAtYUsesTheElementHeightAroundTheCentreLineInclusive(int y, int expected) {
        OptionalInt got = Placement.railAtY(layout(world()), y); // centres 2350 and 3350 (railsTop 850)
        assertThat(got.isPresent() ? got.getAsInt() : -1).isEqualTo(expected);
    }

    @Test
    void railAtYIsEmptyOnAPanelWithoutRails() {
        assertThat(Placement.railAtY(layout(content()), 1100)).isEmpty();
    }

    // ---- checkElementWidth ----

    static Stream<Arguments> widths() {
        return Stream.of(
                Arguments.of("same width", 2, 2, null),
                Arguments.of("shrink to 1 module (2 poles fit)", 1, 2, null),
                Arguments.of("grow into the free gap", 3, 2, null),
                Arguments.of("grow to touch the neighbour", 4, 2, null),
                Arguments.of("grow into the neighbour", 5, 2, Rejection.OVERLAP),
                Arguments.of("grow past the rail", 13, 2, Rejection.OUT_OF_RAIL),
                Arguments.of("width 0", 0, 2, Rejection.INVALID_SIZE),
                Arguments.of("4 poles on 1 module", 1, 4, null),
                Arguments.of("5 poles on 1 module", 1, 5, Rejection.TOO_NARROW_FOR_POLES),
                Arguments.of("8 poles on 2 modules", 2, 8, null),
                Arguments.of("9 poles on 2 modules", 2, 9, Rejection.TOO_NARROW_FOR_POLES));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("widths")
    void checkElementWidthForADevice(String name, int width, int poles, Rejection expected) {
        Element e1 = R12.elements().get(0);
        assertThat(Placement.checkElementWidth(R12, 12, e1, width, poles, false)).isEqualTo(Optional.ofNullable(expected));
    }

    @Test
    void checkElementWidthForACoilDeviceNeedsOneSlotMore() {
        Device coil = EditorFixtures.device(20, 0, 2, DeviceStyle.CONTACTOR, 2);
        Rail r = rail(10, 150, coil);
        assertThat(Placement.checkElementWidth(r, 12, coil, 1, 3, true)).isEmpty();
        assertThat(Placement.checkElementWidth(r, 12, coil, 1, 4, true)).contains(Rejection.TOO_NARROW_FOR_COIL);
        assertThat(Placement.checkElementWidth(r, 12, coil, 2, 7, true)).isEmpty();
        assertThat(Placement.checkElementWidth(r, 12, coil, 2, 8, true)).contains(Rejection.TOO_NARROW_FOR_COIL);
    }

    @Test
    void checkElementWidthKeepsAnAtsAtLeastTwoModulesWide() {
        Element ats = EditorFixtures.ats(20, 0, 2, 1);
        Rail r = rail(10, 150, ats);
        assertThat(Placement.checkElementWidth(r, 12, ats, 1, 0, false)).contains(Rejection.TOO_NARROW_FOR_ATS);
        assertThat(Placement.checkElementWidth(r, 12, ats, 2, 0, false)).isEmpty();
        assertThat(Placement.checkElementWidth(r, 12, ats, 12, 0, false)).isEmpty();
    }

    @Test
    void checkElementWidthAcceptsAnAccessoryOfAnyWidthThatFits() {
        Element lamp = EditorFixtures.accessory(20, 0, app.electrical.core.model.AccessoryType.LAMP, 1, 1);
        Rail r = rail(10, 150, lamp, dev(21, 3, 1, 1));
        assertThat(Placement.checkElementWidth(r, 12, lamp, 3, 0, false)).isEmpty();
        assertThat(Placement.checkElementWidth(r, 12, lamp, 4, 0, false)).contains(Rejection.OVERLAP);
    }

    // ---- style change problems ----

    @Test
    void styleChangeProblemOnlyAppliesToAChangeFromNonCoilToCoil() {
        Device breaker = dev(20, 0, 1, 4);
        Rail r = rail(10, 150, breaker);
        assertThat(Placement.styleChangeProblem(r, breaker, DeviceStyle.RCD)).isEmpty();
        assertThat(Placement.styleChangeProblem(r, breaker, DeviceStyle.CONTACTOR)).contains(Rejection.TOO_NARROW_FOR_COIL);
        Device contactor = EditorFixtures.device(21, 1, 1, DeviceStyle.CONTACTOR, 3);
        assertThat(Placement.styleChangeProblem(rail(10, 150, contactor), contactor, DeviceStyle.IMPULSE_RELAY)).isEmpty();
        assertThat(Placement.styleChangeProblem(rail(10, 150, contactor), contactor, DeviceStyle.BREAKER)).isEmpty();
    }

    // ---- rows ----

    @Test
    void checkRowPlacementAcceptsFreeSlotsAndRejectsOverlapEndNegativeOffsetAndZeroWidth() {
        List<TerminalBlock> row = List.of(rowBlock(40, 8, 3), rowBlock(41, 20, 2)); // [8,10) and [20,21)
        assertThat(Placement.checkRowPlacement(row, 60, null, 0, 2)).isEmpty();
        assertThat(Placement.checkRowPlacement(row, 60, null, 10, 10)).isEmpty();
        assertThat(Placement.checkRowPlacement(row, 60, null, 58, 2)).isEmpty();
        assertThat(Placement.checkRowPlacement(row, 60, null, 59, 2)).contains(Rejection.OUT_OF_ROW);
        assertThat(Placement.checkRowPlacement(row, 60, null, 9, 2)).contains(Rejection.OVERLAP);
        assertThat(Placement.checkRowPlacement(row, 60, id(40), 8, 6)).isEmpty();
        assertThat(Placement.checkRowPlacement(row, 60, id(40), 8, 13)).contains(Rejection.OVERLAP);
        assertThat(Placement.checkRowPlacement(row, 60, null, -1, 1)).contains(Rejection.NEGATIVE_OFFSET);
        assertThat(Placement.checkRowPlacement(row, 60, null, 0, 0)).contains(Rejection.INVALID_SIZE);
        assertThat(Placement.checkRowPlacement(row, 60, 0, 2)).isEmpty();
    }

    @Test
    void nearestFreeRowOffsetPicksTheWantedOffsetTheNearestFreeOneAndTheLeftOnATie() {
        List<TerminalBlock> row = List.of(rowBlock(40, 2, 2), rowBlock(41, 5, 2)); // [2,3) and [5,6); capacity 8
        assertThat(Placement.nearestFreeRowOffset(row, 8, null, 0, 1)).hasValue(0);
        assertThat(Placement.nearestFreeRowOffset(row, 8, null, 3, 1)).hasValue(3);
        assertThat(Placement.nearestFreeRowOffset(row, 8, null, 4, 2)).hasValue(3);
        assertThat(Placement.nearestFreeRowOffset(row, 8, null, 5, 1)).hasValue(4);
        assertThat(Placement.nearestFreeRowOffset(row, 8, null, 20, 1)).hasValue(7);
        assertThat(Placement.nearestFreeRowOffset(row, 8, id(40), 2, 1)).hasValue(2);
    }

    @Test
    void nearestFreeRowOffsetIsEmptyWhenNothingFits() {
        assertThat(Placement.nearestFreeRowOffset(List.of(rowBlock(40, 0, 6)), 3, null, 0, 1)).isEmpty();
        assertThat(Placement.nearestFreeRowOffset(List.of(), 2, null, 0, 3)).isEmpty();
    }

    @Test
    void firstFreeRowOffsetScansFromTheLeft() {
        assertThat(Placement.firstFreeRowOffset(List.of(rowBlock(40, 0, 2), rowBlock(41, 1, 2)), 4, 1)).hasValue(2);
        assertThat(Placement.firstFreeRowOffset(List.of(rowBlock(40, 0, 2)), 1, 1)).isEmpty();
    }

    // ---- inRowBand ----

    static Stream<Arguments> rowBands() {
        return Stream.of(Arguments.of(449, null), Arguments.of(450, Row.TOP), Arguments.of(575, Row.TOP),
                Arguments.of(700, Row.TOP), Arguments.of(701, null), Arguments.of(999, null),
                Arguments.of(1000, Row.BOTTOM), Arguments.of(1250, Row.BOTTOM), Arguments.of(1251, null),
                Arguments.of(0, null));
    }

    @ParameterizedTest(name = "y={0} -> {1}")
    @MethodSource("rowBands")
    void inRowBandCoversBothTerminalRowBandsWithInclusiveEdges(int y, Row expected) {
        // default panel: topRowY 450 (band 450..700), no rails, bottomRowY 1000 (band 1000..1250)
        assertThat(Placement.inRowBand(layout(content()), y)).isEqualTo(Optional.ofNullable(expected));
    }

    @Test
    void inRowBandFollowsATallerDrawing() {
        PanelContent tall = EditorFixtures.content(24, List.of(inputCable(1, 2)), List.of(outputCable(4, 5)),
                List.of(rail(10, 150)));
        Layout l = layout(tall); // rail cy 2350 -> sideBottom 2800; bottomRowY 2950
        assertThat(Placement.inRowBand(l, 2950)).contains(Row.BOTTOM);
        assertThat(Placement.inRowBand(l, 3200)).contains(Row.BOTTOM);
        assertThat(Placement.inRowBand(l, 3201)).isEmpty(); // the cable band lies below the row
        assertThat(Placement.inRowBand(l, 1000)).isEmpty();
    }

    // ---- checkRailWidth ----

    static Stream<Arguments> railWidths() {
        return Stream.of(Arguments.of("exactly the rightmost end", 10, null), Arguments.of("wider", 11, null),
                Arguments.of("60 modules", 60, null),
                Arguments.of("one module under the rightmost end", 9, Rejection.RAIL_TOO_NARROW),
                Arguments.of("0", 0, Rejection.INVALID_SIZE), Arguments.of("61", 61, Rejection.INVALID_SIZE),
                Arguments.of("negative", -3, Rejection.INVALID_SIZE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("railWidths")
    void checkRailWidth(String name, int width, Rejection expected) {
        assertThat(Placement.checkRailWidth(withRails(content(), R12), width)).isEqualTo(Optional.ofNullable(expected));
    }

    @Test
    void anEmptyRailCanShrinkToOneModule() {
        assertThat(Placement.checkRailWidth(withRails(content(), rail(1, 150)), 1)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"top", "bottom"})
    void aTerminalRowLimitsTheWidthByItsRightmostEnd(String row) {
        PanelContent c = row.equals("top") ? withRows(content(), List.of(rowBlock(40, 5, 4)), List.of())
                : withRows(content(), List.of(), List.of(rowBlock(40, 5, 4))); // ends at module 7
        assertThat(Placement.checkRailWidth(c, 7)).isEmpty();
        assertThat(Placement.checkRailWidth(c, 6)).contains(Rejection.ROW_OVERFLOW);
    }

    @Test
    void inputCablesNeverLimitTheRailWidth() {
        PanelContent c = EditorFixtures.content(24, List.of(inputCable(1, 2, 3, 4, 5)), List.of(), List.of());
        assertThat(Placement.checkRailWidth(c, 1)).isEmpty();
    }

    @Test
    void aRailItemIsReportedBeforeARowOverflow() {
        PanelContent c = withRows(withRails(content(), R12), List.of(rowBlock(40, 0, 2)), List.of());
        assertThat(Placement.checkRailWidth(c, 9)).contains(Rejection.RAIL_TOO_NARROW);
    }

    @Test
    void aFullRailHasNoFreeOffsetForAnyWidth() {
        List<Element> full = IntStream.range(0, 60).mapToObj(i -> (Element) dev(100 + i, i, 1, 1)).toList();
        Rail r = rail(10, 150, full, List.of(), List.of());
        assertThat(Placement.firstFreeOffset(r, 60, 1)).isEmpty();
        assertThat(Placement.nearestFreeOffset(r, 60, null, 10, 1)).isEmpty();
    }
}
