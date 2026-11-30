package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.block;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.newWire;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.wire;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Direction;
import app.electrical.core.geometry.Pt;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Bend;
import app.electrical.core.model.Device;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Route repair after layout changes, bend editing and the manual drawing helpers (port of the web routes spec). */
class RoutesTest {

    private static final String W = id(30);

    /**
     * C1 (id1: wires id2 at (100,300), id3 at (150,300)); R id10 24 modules (cy 2350, railsTop 850): E id20 offset
     * {@code offset} width 2 poles 2 (default offset 2: inputs (638,1900),(813,1900); outputs (638,2800),(813,2800));
     * B id40 offset 8 width 1 contacts 2 (left side (1625,1938),(1625,2013)).
     */
    private static PanelContent scene(List<Wire> wires, int offset, int spacingMm) {
        return new PanelContent(24, app.electrical.core.model.CableSide.TOP, app.electrical.core.model.CableSide.BOTTOM,
                List.of(inputCable(1, 2, 3)), List.of(), List.of(), List.of(),
                List.of(rail(10, spacingMm, List.of(dev(20, offset, 2, 2)), List.of(block(40, 8, 2)), List.of())), wires);
    }

    private static PanelContent scene(List<Wire> wires) {
        return scene(wires, 2, 150);
    }

    private static Wire w30(PanelContent c) {
        return c.wires().stream().filter(w -> w.id().equals(W)).findFirst().orElseThrow();
    }

    private static List<Pt> bends(PanelContent c) {
        return Routes.bendPoints(w30(c));
    }

    private static boolean axisAligned(List<Pt> pts) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            if (pts.get(i).x() != pts.get(i + 1).x() && pts.get(i).y() != pts.get(i + 1).y()) {
                return false;
            }
        }
        return true;
    }

    private static List<Pt> polyline(PanelContent c) {
        var layout = layout(c);
        Wire w = w30(c);
        List<Pt> pts = new ArrayList<>();
        pts.add(Terminals.endpointPoint(layout, w.start()).orElseThrow());
        pts.addAll(Routes.bendPoints(w));
        pts.add(Terminals.endpointPoint(layout, w.end()).orElseThrow());
        return pts;
    }

    private static List<Pt> autoBends(PanelContent c, Wire wire) {
        return Routes.autoRouteFor(layout(c), wire).orElseThrow();
    }

    // ---- (a) rigid translation ----

    @Test
    void aSpacingChangeShiftingBothEndsTranslatesEveryBendDiagonalsIncluded() {
        Wire wire = wire(30, EditorFixtures.out(20, 0), term(40, 0), p(700, 2600), p(900, 2000), p(1100, 1700));
        PanelContent before = scene(List.of(wire));
        PanelContent after = scene(List.of(wire), 2, 160); // +10 mm = +100 u for both devices
        assertThat(Terminals.endpointPoint(layout(before), wire.start())).contains(p(638, 2800));
        assertThat(Terminals.endpointPoint(layout(after), wire.start())).contains(p(638, 2900));
        PanelContent repaired = Routes.repairRoutes(before, after);
        assertThat(bends(repaired)).containsExactly(p(700, 2700), p(900, 2100), p(1100, 1800));
    }

    @Test
    void aNewInputCableShiftsTwoWiresOfTheSameCableHorizontally() {
        Wire wire = wire(30, cw(2), cw(3), p(300, 700), p(400, 700));
        PanelContent before = scene(List.of(wire));
        // a 1-wire cable in front: 100 (box) + 100 (gap) = 200 u
        PanelContent after = Edit.withInputCables(before, List.of(inputCable(9, 8), before.inputCables().get(0)));
        assertThat(bends(Routes.repairRoutes(before, after))).containsExactly(p(500, 700), p(600, 700));
    }

    @Test
    void aWireWithoutBendsStaysWithoutBends() {
        Wire wire = wire(30, EditorFixtures.out(20, 0), term(40, 0));
        PanelContent before = scene(List.of(wire));
        PanelContent after = scene(List.of(wire), 2, 160);
        assertThat(Routes.repairRoutes(before, after)).isSameAs(after);
    }

    @Test
    void aTranslationThatLeavesTheCoordinateGridDrawsTheAutomaticRouteInstead() {
        Wire wire = wire(30, EditorFixtures.out(20, 0), term(40, 0), p(700, 5));
        PanelContent before = scene(List.of(wire));
        PanelContent after = scene(List.of(wire), 2, 0); // shifts both ends up by 1500 u: the bend would be at y = -1495
        List<Pt> bends = bends(Routes.repairRoutes(before, after));
        // start (638, 1300) leaves down (stub 1400); end (1625, 438) is entered from the left (stub 1525)
        assertThat(bends).containsExactly(p(638, 1400), p(1525, 1400), p(1525, 438));
        assertThat(bends).allMatch(b -> b.x() >= 0 && b.y() >= 0);
    }

    // ---- (b) automatic route re-routed ----

    private static PanelContent autoScene(int offset, int spacingMm) {
        Wire probe = wire(30, cw(2), in(20, 0));
        PanelContent bare = scene(List.of(probe), offset, spacingMm);
        return scene(List.of(new Wire(probe.id(), probe.colour(), probe.crossSection(), probe.start(), probe.end(),
                Routes.toBends(autoBends(bare, probe)))), offset, spacingMm);
    }

    @Test
    void anUntouchedAutomaticRouteIsRoutedAgainAfterTheEndElementMovedHorizontally() {
        PanelContent before = autoScene(2, 150);
        assertThat(bends(before)).containsExactly(p(100, 1100), p(638, 1100));
        PanelContent after = scene(before.wires(), 4, 150);
        assertThat(bends(Routes.repairRoutes(before, after))).containsExactly(p(100, 1100), p(988, 1100));
    }

    @Test
    void theChannelFollowsTheMidpointAfterTheEndMovedVertically() {
        PanelContent before = autoScene(2, 150);
        PanelContent stale = scene(before.wires(), 2, 250); // rail centre 3350, pole input at y 2900 (stub 2800)
        assertThat(bends(Routes.repairRoutes(before, stale))).containsExactly(p(100, 1600), p(638, 1600));
    }

    @Test
    void repairReturnsTheVeryContentWhenNothingMoved() {
        PanelContent before = autoScene(2, 150);
        PanelContent after = scene(before.wires(), 2, 150); // a new object, the same geometry
        assertThat(Routes.repairRoutes(before, after)).isSameAs(after);
    }

    @Test
    void unaffectedWiresKeepTheirIdentity() {
        Wire unaffected = wire(31, cw(2), cw(3), p(100, 700), p(150, 700));
        Wire moved = wire(30, cw(2), in(20, 0), p(100, 1050), p(638, 1050));
        PanelContent before = scene(List.of(moved, unaffected));
        PanelContent after = scene(before.wires(), 4, 150);
        PanelContent repaired = Routes.repairRoutes(before, after);
        assertThat(repaired.wires().get(1)).isSameAs(unaffected);
        assertThat(repaired.wires().get(0)).isNotSameAs(moved);
        assertThat(repaired.wires().get(0).id()).isEqualTo(moved.id());
    }

    // ---- (c) user bends re-anchored ----

    private static PanelContent movedEnd(PanelContent c, int offset) {
        return scene(c.wires(), offset, 150);
    }

    @Test
    void theLastBendMovesOntoTheNewTerminalLineWhenTheLastSegmentIsPerpendicular() {
        PanelContent before = scene(List.of(wire(30, cw(2), in(20, 0), p(100, 800), p(638, 800))));
        PanelContent repaired = Routes.repairRoutes(before, movedEnd(before, 4));
        assertThat(bends(repaired)).containsExactly(p(100, 800), p(988, 800));
        assertThat(axisAligned(polyline(repaired))).isTrue();
    }

    @Test
    void oneElbowIsInsertedWhenTheLastTwoSegmentsAreCollinear() {
        PanelContent before = scene(List.of(wire(30, cw(2), in(20, 0), p(100, 1000), p(638, 1000), p(638, 1300))));
        PanelContent repaired = Routes.repairRoutes(before, movedEnd(before, 4));
        assertThat(bends(repaired)).containsExactly(p(100, 1000), p(638, 1000), p(638, 1300), p(988, 1300));
        assertThat(axisAligned(polyline(repaired))).isTrue();
    }

    @Test
    void oneElbowIsInsertedAtTheStartWhenTheStartMovesSidewaysAlongACollinearFirstSegment() {
        PanelContent before = scene(List.of(wire(30, cw(2), in(20, 0), p(100, 700), p(100, 1000), p(638, 1000))));
        PanelContent after = Edit.withInputCables(before, List.of(inputCable(9, 8), before.inputCables().get(0)));
        PanelContent repaired = Routes.repairRoutes(before, after); // start x 100 -> 300
        assertThat(bends(repaired)).containsExactly(p(300, 700), p(100, 700), p(100, 1000), p(638, 1000));
        assertThat(axisAligned(polyline(repaired))).isTrue();
    }

    @Test
    void userPlacedCollinearBendsItDidNotTouchAreKept() {
        PanelContent before = scene(List.of(wire(30, cw(2), in(20, 0), p(100, 800), p(100, 900), p(638, 900))));
        assertThat(bends(Routes.repairRoutes(before, movedEnd(before, 4)))).containsExactly(p(100, 800), p(100, 900),
                p(988, 900));
    }

    @Test
    void theRouteIsLeftAloneWhenTheMovedTerminalStaysOnItsLastSegmentLine() {
        Wire wire = wire(30, cw(2), in(20, 0), p(100, 800), p(638, 800));
        PanelContent before = scene(List.of(wire));
        PanelContent after = scene(List.of(wire), 2, 250); // the end moves straight down along x = 638
        PanelContent repaired = Routes.repairRoutes(before, after);
        assertThat(repaired).isSameAs(after);
        assertThat(w30(repaired)).isSameAs(wire);
    }

    @Test
    void aLongZigZagStaysOrthogonalWhenTheEndMoves() {
        PanelContent before = scene(List.of(wire(30, cw(2), in(20, 0), p(100, 700), p(500, 700), p(500, 900), p(638, 900))));
        PanelContent repaired = Routes.repairRoutes(before, movedEnd(before, 6));
        assertThat(axisAligned(polyline(repaired))).isTrue();
        assertThat(bends(repaired).subList(0, 3)).containsExactly(p(100, 700), p(500, 700), p(500, 900));
    }

    // ---- 50-bend cap in repair ----

    /** 47 collinear bends down x=100, then a horizontal jog to x=638 and one collinear bend above the end. */
    private static Pt[] zigzag(int collinear) {
        List<Pt> out = new ArrayList<>();
        for (int i = 0; i < collinear; i++) {
            out.add(p(100, 500 + 10 * i));
        }
        out.add(p(100, 1000));
        out.add(p(638, 1000));
        out.add(p(638, 1300));
        return out.toArray(Pt[]::new);
    }

    @Test
    void anElbowIsAddedWhileTheResultStaysWithinFiftyBends() {
        PanelContent before = scene(List.of(wire(30, cw(2), in(20, 0), zigzag(46)))); // 49 bends
        List<Pt> bends = bends(Routes.repairRoutes(before, movedEnd(before, 4)));
        assertThat(bends).hasSize(50);
        assertThat(bends.get(49)).isEqualTo(p(988, 1300));
    }

    @Test
    void theAutomaticRouteIsUsedWhenTheElbowWouldMakeFiftyOneBends() {
        Wire wire = wire(30, cw(2), in(20, 0), zigzag(47)); // 50 bends
        PanelContent before = scene(List.of(wire));
        PanelContent after = movedEnd(before, 4);
        List<Pt> bends = bends(Routes.repairRoutes(before, after));
        assertThat(bends).containsExactly(p(100, 1100), p(988, 1100));
        assertThat(bends).isEqualTo(autoBends(after, wire));
    }

    // ---- scope and edge cases ----

    private static PanelContent autoMoved() {
        return autoScene(2, 150);
    }

    @Test
    void onlyTheWiresListedInWireIdsAreRepaired() {
        PanelContent before = autoMoved();
        PanelContent after = movedEnd(before, 4);
        assertThat(Routes.repairRoutes(before, after, java.util.Set.of(id(99)))).isSameAs(after);
        assertThat(bends(Routes.repairRoutes(before, after, java.util.Set.of(W)))).containsExactly(p(100, 1100), p(988, 1100));
    }

    @Test
    void repairReturnsAfterUntouchedWhenBeforeIsAfterAndNoIdsAreGiven() {
        PanelContent c = autoMoved();
        assertThat(Routes.repairRoutes(c, c)).isSameAs(c);
    }

    @Test
    void aWireWhoseEndpointNoLongerExistsIsNotTouched() {
        PanelContent before = autoMoved();
        PanelContent after = Edit.withRails(before, List.of(rail(10, 150, List.of(), List.of(block(40, 8, 2)), List.of())));
        assertThat(Routes.repairRoutes(before, after)).isSameAs(after);
    }

    @Test
    void aWireThatDidNotExistBeforeIsNotTouched() {
        PanelContent before = scene(List.of());
        PanelContent after = scene(List.of(wire(30, cw(2), in(20, 0), p(1, 1))));
        assertThat(Routes.repairRoutes(before, after)).isSameAs(after);
    }

    @Test
    void swappingTheElementSidesReroutesTheAutomaticWireToTheOtherEdge() {
        PanelContent before = autoMoved();
        Device e = (Device) before.rails().get(0).elements().get(0);
        PanelContent after = Edit.replaceRail(before, 0, Edit.withElements(before.rails().get(0),
                List.of(EditorFixtures.swapped(e))));
        assertThat(Terminals.endpointDirection(layout(after), in(20, 0))).contains(Direction.DOWN);
        assertThat(bends(Routes.repairRoutes(before, after)))
                .isEqualTo(AutoRoute.autoRoute(p(100, 300), Direction.DOWN, p(638, 2800), Direction.DOWN));
    }

    @Test
    void autoRouteForKnownEndpointsAndEmptyForUnknownOnes() {
        PanelContent c = scene(List.of());
        var layout = layout(c);
        assertThat(Routes.autoRouteFor(layout, wire(30, cw(2), in(20, 0)))).contains(List.of(p(100, 1100), p(638, 1100)));
        assertThat(Routes.autoRouteFor(layout, wire(30, cw(99), in(20, 0)))).isEmpty();
        assertThat(Routes.autoRouteFor(layout, wire(30, cw(2), term(40, 5)))).isEmpty(); // index past the count
        assertThat(Routes.autoRouteFor(layout, wire(30, cw(2), term(40, 1)))).contains(List.of(p(100, 2013)));
    }

    // ---- moveBend ----

    private static final Routes.WirePath TWO = new Routes.WirePath(p(300, 450), p(638, 1650),
            List.of(p(300, 1050), p(638, 1050)));
    private static final Routes.WirePath FOUR = new Routes.WirePath(p(300, 450), p(638, 500),
            List.of(p(300, 1100), p(469, 1100), p(469, 400), p(638, 400)));

    static Stream<Arguments> moves() {
        return Stream.of(
                Arguments.of("first bend: x locked by the start terminal, y free, next bend follows y", TWO, 0,
                        p(350, 900), List.of(p(300, 900), p(638, 900))),
                Arguments.of("last bend: x locked by the end terminal, previous bend follows y", TWO, 1, p(700, 1200),
                        List.of(p(300, 1200), p(638, 1200))),
                Arguments.of("middle bend of a 4-bend route drags both neighbours along their shared coordinates", FOUR, 1,
                        p(500, 1200), List.of(p(300, 1200), p(500, 1200), p(500, 400), p(638, 400))),
                Arguments.of("moving the second middle bend", FOUR, 2, p(520, 300),
                        List.of(p(300, 1100), p(520, 1100), p(520, 300), p(638, 300))),
                Arguments.of("clamps to the 0 .. 999999 grid", FOUR, 1, p(-50, 2_000_000),
                        List.of(p(300, 999_999), p(0, 999_999), p(0, 400), p(638, 400))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("moves")
    void moveBendMovesTheBendAndItsSharedCoordinateNeighbours(String name, Routes.WirePath path, int k, Pt to,
            List<Pt> expected) {
        assertThat(Routes.moveBend(path, k, to)).isEqualTo(expected);
    }

    @Test
    void moveBendNeverMovesTheTerminalsAndKeepsTheirNumberOfBends() {
        assertThat(Routes.moveBend(TWO, 0, p(1000, 2000))).hasSize(2);
        assertThat(TWO.start()).isEqualTo(p(300, 450));
    }

    @Test
    void moveBendWithAnOutOfRangeIndexReturnsTheBendsUnchanged() {
        assertThat(Routes.moveBend(TWO, 7, p(1, 1))).isEqualTo(TWO.bends());
    }

    @Test
    void moveBendDoesNotMutateTheInputPath() {
        List<Pt> snapshot = new ArrayList<>(FOUR.bends());
        Routes.moveBend(FOUR, 1, p(900, 900));
        assertThat(FOUR.bends()).isEqualTo(snapshot);
    }

    @Test
    void moveBendKeepsAnOrthogonalRouteOrthogonalForAnyTarget() {
        Pt[] targets = {p(0, 0), p(300, 450), p(1000, 1000), p(638, 1650), p(20, 3000), p(999_999, 999_999), p(469, 400)};
        for (Routes.WirePath path : List.of(TWO, FOUR)) {
            for (int k = 0; k < path.bends().size(); k++) {
                for (Pt to : targets) {
                    List<Pt> all = new ArrayList<>();
                    all.add(path.start());
                    all.addAll(Routes.moveBend(path, k, to));
                    all.add(path.end());
                    assertThat(axisAligned(all)).as("bend %d to %s", k, to).isTrue();
                }
            }
        }
    }

    // ---- insertBend / nearestSegment ----

    static Stream<Arguments> inserts() {
        return Stream.of(
                Arguments.of("on the horizontal channel", 1, p(500, 1200), List.of(p(300, 1050), p(500, 1050), p(638, 1050))),
                Arguments.of("on the first vertical segment (inserted first)", 0, p(310, 800),
                        List.of(p(300, 800), p(300, 1050), p(638, 1050))),
                Arguments.of("on the last vertical segment (appended)", 2, p(700, 1300),
                        List.of(p(300, 1050), p(638, 1050), p(638, 1300))),
                Arguments.of("beyond the segment end clamps to the end of the segment", 1, p(2000, 1050),
                        List.of(p(300, 1050), p(638, 1050), p(638, 1050))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("inserts")
    void insertBendAddsACollinearBendAtTheProjection(String name, int segment, Pt point, List<Pt> expected) {
        assertThat(Routes.insertBend(TWO, segment, point)).contains(expected);
    }

    @Test
    void insertBendIsEmptyAtTheFiftyBendCapAndOkJustBelowIt() {
        Routes.WirePath full = new Routes.WirePath(p(0, 0), p(0, 1000),
                IntStream.range(0, 50).mapToObj(i -> p(0, 10 + i)).toList());
        assertThat(Routes.insertBend(full, 3, p(0, 20))).isEmpty();
        Routes.WirePath almost = new Routes.WirePath(full.start(), full.end(), full.bends().subList(0, 49));
        assertThat(Routes.insertBend(almost, 3, p(0, 20))).get().asList().hasSize(50);
    }

    @Test
    void insertBendIsEmptyForASegmentThatDoesNotExist() {
        assertThat(Routes.insertBend(TWO, 9, p(1, 1))).isEmpty();
        assertThat(Routes.insertBend(TWO, -1, p(1, 1))).isEmpty();
    }

    @Test
    void insertBendWorksOnAWireWithoutBends() {
        Routes.WirePath straight = new Routes.WirePath(p(300, 450), p(300, 1650), List.of());
        assertThat(Routes.insertBend(straight, 0, p(310, 900))).contains(List.of(p(300, 900)));
    }

    static Stream<Arguments> nearest() {
        return Stream.of(Arguments.of(p(305, 800), 0), Arguments.of(p(500, 1100), 1), Arguments.of(p(640, 1400), 2),
                Arguments.of(p(300, 1049), 0));
    }

    @ParameterizedTest
    @MethodSource("nearest")
    void nearestSegmentFindsTheClosestSegmentAndTheFirstOnTies(Pt point, int expected) {
        assertThat(Routes.nearestSegment(TWO, point)).isEqualTo(expected);
    }

    @Test
    void nearestSegmentOfABendlessWireIsZero() {
        assertThat(Routes.nearestSegment(new Routes.WirePath(p(0, 0), p(10, 0), List.of()), p(5, 5))).isZero();
    }

    // ---- removeBend ----

    private static final Routes.WirePath COLLINEAR = new Routes.WirePath(p(300, 450), p(638, 1650),
            List.of(p(300, 700), p(300, 900), p(638, 900)));

    @Test
    void removingACollinearFirstBendNeedsNoRealignment() {
        assertThat(Routes.removeBend(COLLINEAR, 0)).contains(List.of(p(300, 900), p(638, 900)));
    }

    @Test
    void removingTheLastBendRealignsThePreviousOneOntoTheTerminalLine() {
        assertThat(Routes.removeBend(COLLINEAR, 2)).contains(List.of(p(300, 700), p(300, 1650)));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 3, 99})
    void removeBendIsEmptyForAnIndexOutOfRange(int k) {
        assertThat(Routes.removeBend(COLLINEAR, k)).isEmpty();
    }

    @Test
    void removeBendDoesNotMutateTheInputPath() {
        List<Pt> snapshot = new ArrayList<>(COLLINEAR.bends());
        Routes.removeBend(COLLINEAR, 2);
        assertThat(COLLINEAR.bends()).isEqualTo(snapshot);
    }

    @Test
    void removingTheOnlyBendOfAWireWhoseTerminalsAreAlignedLeavesAStraightWire() {
        Routes.WirePath straightish = new Routes.WirePath(p(300, 450), p(300, 1650), List.of(p(300, 900)));
        assertThat(Routes.removeBend(straightish, 0)).contains(List.of());
    }

    static Stream<Arguments> everyBend() {
        List<Arguments> out = new ArrayList<>();
        for (Object[] route : new Object[][] {{"2-bend channel", TWO}, {"4-bend detour", FOUR},
                {"collinear stairs", COLLINEAR}}) {
            Routes.WirePath path = (Routes.WirePath) route[1];
            for (int k = 0; k < path.bends().size(); k++) {
                out.add(Arguments.of(route[0] + ", bend " + k, path, k));
            }
        }
        return out.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("everyBend")
    void removeBendNeverLeavesADiagonalSegment(String name, Routes.WirePath path, int k) {
        Optional<List<Pt>> out = Routes.removeBend(path, k);
        if (out.isPresent()) {
            List<Pt> all = new ArrayList<>();
            all.add(path.start());
            all.addAll(out.get());
            all.add(path.end());
            assertThat(axisAligned(all)).isTrue();
        }
    }

    // ---- manual drawing ----

    static Stream<Arguments> snaps() {
        Pt last = p(300, 450);
        return Stream.of(
                Arguments.of("the horizontal axis when the pointer is closer to it", last, p(500, 470), p(500, 450)),
                Arguments.of("the vertical axis when the pointer is closer to it", last, p(310, 900), p(300, 900)),
                Arguments.of("horizontal on a tie", last, p(400, 550), p(400, 450)),
                Arguments.of("a pointer on the last point", last, p(300, 450), p(300, 450)),
                Arguments.of("the 1 mm grid (x rounds down)", last, p(504, 452), p(500, 450)),
                Arguments.of("the 1 mm grid (x rounds half up)", last, p(505, 460), p(510, 450)),
                Arguments.of("the 1 mm grid (y)", last, p(302, 903), p(300, 900)),
                Arguments.of("left of the drawing: clamped to 0", last, p(-500, 450), p(0, 450)),
                Arguments.of("past the range: clamped to 999999", last, p(2_000_000, 450), p(999_999, 450)),
                Arguments.of("above the drawing: clamped to 0", last, p(300, -900), p(300, 0)),
                Arguments.of("an off-grid last coordinate stays on the fixed axis", p(305, 455), p(505, 460), p(510, 455)));
    }

    @ParameterizedTest(name = "snaps to {0}")
    @MethodSource("snaps")
    void snapToAxisSnapsToTheCloserAxisOnAOneMillimetreGrid(String name, Pt last, Pt pointer, Pt expected) {
        assertThat(Routes.snapToAxis(last, pointer)).isEqualTo(expected);
    }

    @Test
    void snapToAxisAlwaysReturnsAPointAlignedWithTheLastOne() {
        Pt last = p(300, 450);
        for (int x : new int[] {-30, 0, 7, 299, 300, 301, 1234}) {
            for (int y : new int[] {-30, 0, 9, 449, 450, 451, 2222}) {
                Pt out = Routes.snapToAxis(last, p(x, y));
                assertThat(out.x() == last.x() || out.y() == last.y()).as("%d,%d", x, y).isTrue();
            }
        }
    }

    static Stream<Arguments> noElbow() {
        return Stream.of(
                Arguments.of("aligned vertically with the start", p(300, 450), List.of(), p(300, 2050), List.of()),
                Arguments.of("aligned horizontally with the start", p(300, 450), List.of(), p(900, 450), List.of()),
                Arguments.of("last bend aligned with the end (same y)", p(300, 450), List.of(p(300, 2050)), p(638, 2050),
                        List.of(p(300, 2050))),
                Arguments.of("last bend aligned with the end (same x)", p(300, 450), List.of(p(638, 450)), p(638, 2050),
                        List.of(p(638, 450))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("noElbow")
    void finishDrawnRouteAddsNoElbowWhenTheLastPointIsAligned(String name, Pt start, List<Pt> bends, Pt end,
            List<Pt> expected) {
        assertThat(Routes.finishDrawnRoute(start, bends, end, Direction.UP)).isEqualTo(expected);
    }

    static Stream<Arguments> elbows() {
        return Stream.of(
                Arguments.of("from the start", p(300, 450), List.of(), p(288, 2050), List.of(p(288, 450))),
                Arguments.of("from the last bend", p(300, 450), List.of(p(300, 800)), p(638, 2050),
                        List.of(p(300, 800), p(638, 800))),
                Arguments.of("from two bends", p(300, 450), List.of(p(300, 800), p(500, 800)), p(638, 2050),
                        List.of(p(300, 800), p(500, 800), p(638, 800))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("elbows")
    void finishDrawnRouteAddsExactlyOneElbowAtEndXLastYForAVerticalContact(String name, Pt start, List<Pt> bends, Pt end,
            List<Pt> expected) {
        List<Pt> out = Routes.finishDrawnRoute(start, bends, end, Direction.UP);
        assertThat(out).isEqualTo(expected);
        assertThat(out).hasSize(bends.size() + 1);
    }

    @Test
    void finishDrawnRouteEntersAHorizontalContactHorizontally() {
        assertThat(Routes.finishDrawnRoute(p(300, 450), List.of(p(300, 800)), p(638, 2050), Direction.LEFT))
                .containsExactly(p(300, 800), p(300, 2050));
        assertThat(Routes.finishDrawnRoute(p(300, 450), List.of(), p(638, 2050), Direction.RIGHT))
                .containsExactly(p(300, 2050));
    }

    @Test
    void aFinishedRouteIsOrthogonalForAnyOrthogonalClicks() {
        Pt start = p(300, 450);
        for (Pt end : List.of(p(300, 2050), p(288, 2050), p(900, 450), p(100, 100), p(300, 450))) {
            for (List<Pt> bends : List.of(List.<Pt>of(), List.of(p(300, 800)), List.of(p(300, 800), p(700, 800)),
                    List.of(p(700, 450), p(700, 900)))) {
                List<Pt> all = new ArrayList<>(List.of(start));
                all.addAll(Routes.finishDrawnRoute(start, bends, end, Direction.UP));
                all.add(end);
                assertThat(axisAligned(all)).as("%s %s", end, bends).isTrue();
            }
        }
    }

    @Test
    void finishDrawnRouteDoesNotMutateTheClickedBendsAndReturnsANewList() {
        List<Pt> bends = new ArrayList<>(List.of(p(300, 800)));
        List<Pt> out = Routes.finishDrawnRoute(p(300, 450), bends, p(300, 2050), Direction.UP);
        assertThat(bends).containsExactly(p(300, 800));
        assertThat(out).isNotSameAs(bends);
    }

    @Test
    void aWireFinishedThisWayIsAcceptedByAddWire() {
        PanelContent w = world();
        List<Pt> bends = Routes.finishDrawnRoute(p(100, 300), List.of(p(100, 800), p(700, 800)), p(288, 1900), Direction.UP);
        assertThat(WireCommands.addWire(newWire(60, cw(2), in(20, 0), bends)).apply(w).ok()).isTrue();
    }

    // ---- addWire validates the drawn route ----

    private static CommandResult drawn(List<Pt> bends, PanelContent base) {
        return WireCommands.addWire(newWire(60, cw(2), in(20, 0), bends)).apply(base);
    }

    @Test
    void addWireStoresTheBendsExactlyAsDrawn() {
        PanelContent out = run(world(), WireCommands.addWire(newWire(60, cw(2), in(20, 0), List.of(p(100, 800), p(288, 800)))));
        assertThat(Routes.bendPoints(out.wires().get(4))).containsExactly(p(100, 800), p(288, 800));
    }

    @Test
    void addWireAcceptsAStraightWireBetweenAlignedContactsAndARouteThatGoesAround() {
        PanelContent out = run(world(), WireCommands.addWire(newWire(60, cw(2), cw(3), List.of())));
        assertThat(out.wires().get(4).bends()).isEmpty();
        assertThat(drawn(List.of(p(100, 200), p(900, 200), p(900, 1900)), world()).ok()).isTrue();
    }

    static Stream<Arguments> diagonals() {
        return Stream.of(
                Arguments.of("a diagonal first segment", List.of(p(110, 1050), p(288, 1050))),
                Arguments.of("a diagonal last segment", List.of(p(100, 1050))),
                Arguments.of("a diagonal middle segment", List.of(p(100, 800), p(200, 900), p(288, 900))),
                Arguments.of("no bends between misaligned contacts", List.<Pt>of()));
    }

    @ParameterizedTest(name = "rejects {0}")
    @MethodSource("diagonals")
    void addWireRejectsARouteThatIsNotOrthogonal(String name, List<Pt> bends) {
        CommandResult.Rejected r = EditorFixtures.rejected(world(), WireCommands.addWire(newWire(60, cw(2), in(20, 0), bends)));
        assertThat(r.reason()).isEqualTo(Rejection.INVALID);
        assertThat(r.detail()).isEqualTo("orthogonal");
    }

    @Test
    void addWireRejectsBendsOutsideTheCoordinateRangeAndAcceptsTheEdges() {
        for (List<Pt> bends : List.of(List.of(p(100, -10), p(288, -10)),
                List.of(p(100, 1_000_000), p(288, 1_000_000)), List.of(p(-5, 300), p(-5, 1900)))) {
            CommandResult.Rejected r = EditorFixtures.rejected(world(), WireCommands.addWire(newWire(60, cw(2), in(20, 0), bends)));
            assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
            assertThat(r.detail()).isEqualTo("coordinates");
        }
        assertThat(drawn(List.of(p(100, 0), p(288, 0)), world()).ok()).isTrue();
        assertThat(drawn(List.of(p(100, 999_999), p(288, 999_999)), world()).ok()).isTrue();
    }

    @Test
    void addWireAcceptsExactlyFiftyBendsAndRejectsFiftyOne() {
        List<Pt> fifty = new ArrayList<>(IntStream.range(0, 49).mapToObj(i -> p(100, 500 + i)).toList());
        fifty.add(p(100, 1900)); // aligned with the pole input row
        assertThat(fifty).hasSize(50);
        assertThat(drawn(fifty, world()).ok()).isTrue();
        List<Pt> fiftyOne = new ArrayList<>(fifty);
        fiftyOne.add(0, p(100, 499));
        assertThat(rejection(world(), WireCommands.addWire(newWire(60, cw(2), in(20, 0), fiftyOne)))).isEqualTo(Rejection.LIMIT);
    }

    @Test
    void addWireRespectsTheTotalCapOfTwentyThousandBends() {
        List<Bend> heavyBends = IntStream.range(0, 50).mapToObj(i -> new Bend(300, 450)).toList();
        java.util.function.IntFunction<PanelContent> heavy = n -> EditorFixtures.withWires(world(),
                IntStream.range(0, n).mapToObj(i -> new Wire(id(1000 + i), app.electrical.core.model.WireColour.BROWN,
                        app.electrical.core.model.CrossSection.MM2_2_5, cw(2), cw(3), heavyBends)).toList());
        List<Pt> route = new ArrayList<>(IntStream.range(0, 49).mapToObj(i -> p(100, 500 + i)).toList());
        route.add(p(100, 1900));
        assertThat(WireCommands.addWire(newWire(60, cw(2), in(20, 0), route)).apply(heavy.apply(399)).ok()).isTrue(); // 19950 + 50
        assertThat(rejection(heavy.apply(400), WireCommands.addWire(newWire(60, cw(2), in(20, 0), route))))
                .isEqualTo(Rejection.LIMIT); // 20000 + 50
        CommandResult.Rejected r = EditorFixtures.rejected(heavy.apply(400),
                WireCommands.addWire(newWire(60, cw(2), in(20, 0), List.of(p(100, 1050), p(288, 1050)))));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("bends");
    }

    @Test
    void addWireKeepsRejectingTheSameTerminalAnUnknownContactAndATakenId() {
        PanelContent w = world();
        assertThat(rejection(w, WireCommands.addWire(newWire(60, cw(2), cw(2), List.of())))).isEqualTo(Rejection.SAME_TERMINAL);
        assertThat(rejection(w, WireCommands.addWire(newWire(60, cw(99), in(20, 0), List.of())))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(w, WireCommands.addWire(newWire(30, cw(2), cw(3), List.of())))).isEqualTo(Rejection.DUPLICATE_ID);
    }

    @Test
    void addWireDoesNotMutateTheSpecBends() {
        List<Pt> bends = new ArrayList<>(List.of(p(100, 800), p(288, 800)));
        run(world(), WireCommands.addWire(newWire(60, cw(2), in(20, 0), bends)));
        assertThat(bends).containsExactly(p(100, 800), p(288, 800));
    }

    @Test
    void endpointsAreAddressedByTheirNodeKeyNotTheContactSide() {
        // the same terminal block contact on the left and on the right is one electrical node
        PanelContent w = world();
        Endpoint left = term(41, 0, app.electrical.core.model.ContactSide.LEFT);
        Endpoint right = term(41, 0, app.electrical.core.model.ContactSide.RIGHT);
        assertThat(rejection(w, WireCommands.addWire(newWire(60, left, right, List.of())))).isEqualTo(Rejection.SAME_TERMINAL);
    }
}
