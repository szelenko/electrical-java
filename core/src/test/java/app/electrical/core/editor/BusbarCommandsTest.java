package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.addAuto;
import static app.electrical.core.editor.EditorFixtures.ats;
import static app.electrical.core.editor.EditorFixtures.block;
import static app.electrical.core.editor.EditorFixtures.busbar;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.diagonalWires;
import static app.electrical.core.editor.EditorFixtures.elementOf;
import static app.electrical.core.editor.EditorFixtures.feed;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.out;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejected;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.runResult;
import static app.electrical.core.editor.EditorFixtures.withAuto;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Busbar;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.validation.PanelValidator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Busbar commands, their cascades into element/rail commands, type-change wire deletion and the live issues. */
class BusbarCommandsTest {

    private static ElementPatch patch() {
        return ElementPatch.none();
    }

    private static Device d(int n, int offset, int poles) {
        return dev(n, offset, 1, poles);
    }

    /**
     * C1 (id1: wires 2, 3), O1 (id4: wire 5); R1 id10: devices d20..d23 at 0..3 (d23 one pole), busbar id60 LN
     * anchored d20 covering d20..d22; R2 id11 empty. W30 cw2 -> feed L, W31 cw3 -> feed N, W32 d22.p0 out -> cw5.
     */
    private static PanelContent busbarWorld() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM,
                List.of(inputCable(1, 2, 3)), List.of(outputCable(4, 5)), List.of(), List.of(),
                List.of(rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 3, 1)),
                        List.of(busbar(60, BusbarType.LN, 20, 3))), rail(11, 100)),
                List.of());
        c = withAuto(c, 30, cw(2), feed(60, 0));
        c = withAuto(c, 31, cw(3), feed(60, 1));
        return withAuto(c, 32, out(22, 0), cw(5));
    }

    private static PanelContent four() {
        return withRails(content(), rail(10, 150, d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 3, 2)));
    }

    private static List<Busbar> busbars(PanelContent c) {
        return c.rails().get(0).busbars();
    }

    @Test
    void theBusbarWorldIsValidAndItsFeedWiresAreOrthogonal() {
        PanelContent w = busbarWorld();
        assertThat(PanelValidator.validateContent(w)).isEmpty();
        assertThat(diagonalWires(w)).isEmpty();
    }

    // ---- addBusbar ----

    @Test
    void addBusbarCoversTheLongestRunOfFreeAdjacentDevicesFromTheAnchor() {
        PanelContent out = run(four(), BusbarCommands.addBusbar(id(60), BusbarType.L, id(20)));
        assertThat(busbars(out)).containsExactly(new Busbar(id(60), BusbarType.L, ItemColour.DEFAULT, id(20), 4));
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void addBusbarAnchoredInTheMiddleCoversTheRestAndBusbarsStayOrderedByAnchorOffset() {
        PanelContent one = run(four(), BusbarCommands.addBusbar(id(61), BusbarType.LN, id(22)));
        PanelContent out = run(one, BusbarCommands.addBusbar(id(60), BusbarType.L, id(20)));
        // d20 may only take d21 now (d22 is covered)
        assertThat(busbars(out)).extracting(Busbar::id, Busbar::count).containsExactly(
                org.assertj.core.groups.Tuple.tuple(id(60), 2), org.assertj.core.groups.Tuple.tuple(id(61), 2));
    }

    @Test
    void addBusbarStopsAtABlockAGapOrADifferentSidesSwapped() {
        Rail r = rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 3, 2), EditorFixtures.swapped(dev(23, 4, 2, 2))),
                List.of(block(40, 2, 2)), List.of());
        PanelContent c = withRails(content(), r);
        assertThat(busbars(run(c, BusbarCommands.addBusbar(id(60), BusbarType.L, id(20)))).get(0).count()).isEqualTo(2);
        assertThat(rejection(c, BusbarCommands.addBusbar(id(60), BusbarType.L, id(22)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
    }

    @Test
    void addBusbarRejectsALoneDeviceAnAtsAnchorAnAlreadyCoveredAnchorAndAnUnknownAnchor() {
        PanelContent lone = withRails(content(), rail(10, 150, d(20, 0, 2)));
        assertThat(rejection(lone, BusbarCommands.addBusbar(id(61), BusbarType.L, id(20)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
        PanelContent withAts = withRails(content(), rail(10, 150, ats(20, 0, 2, 1), d(21, 2, 2)));
        assertThat(rejection(withAts, BusbarCommands.addBusbar(id(61), BusbarType.L, id(20)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
        assertThat(rejection(busbarWorld(), BusbarCommands.addBusbar(id(61), BusbarType.L, id(21)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
        assertThat(rejection(four(), BusbarCommands.addBusbar(id(61), BusbarType.L, id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void addBusbarRejectsATakenId() {
        assertThat(rejection(four(), BusbarCommands.addBusbar(id(21), BusbarType.L, id(20)))).isEqualTo(Rejection.DUPLICATE_ID);
    }

    @Test
    void addBusbarRejectsACoilAnchor() {
        PanelContent c = withRails(content(), rail(10, 150, EditorFixtures.device(20, 0, 1,
                app.electrical.core.model.DeviceStyle.CONTACTOR, 2), d(21, 1, 2)));
        assertThat(rejection(c, BusbarCommands.addBusbar(id(60), BusbarType.L, id(20)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
    }

    @Test
    void addBusbarAcceptsThirtyBusbarsOnARailAndRejectsTheThirtyFirst() {
        List<Element> devices = IntStream.range(0, 60).mapToObj(i -> (Element) d(100 + i, i, 1)).toList();
        PanelContent c = EditorFixtures.withWidth(withRails(content(), rail(10, 150, devices, List.of())), 60);
        for (int i = 0; i < 30; i++) {
            c = run(c, BusbarCommands.addBusbar(id(500 + i), BusbarType.L, id(100 + 2 * i)));
            c = run(c, BusbarCommands.updateBusbar(id(500 + i), BusbarCommands.BusbarPatch.none().withCount(2)));
        }
        assertThat(busbars(c)).hasSize(30);
        CommandResult.Rejected r = rejected(c, BusbarCommands.addBusbar(id(600), BusbarType.L, id(100)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("busbars");
    }

    @Test
    void addBusbarLeavesTheOriginalContentUntouched() {
        PanelContent c = four();
        PanelContent snapshot = four();
        run(c, BusbarCommands.addBusbar(id(60), BusbarType.L, id(20)));
        assertThat(c).isEqualTo(snapshot);
    }

    @ParameterizedTest
    @EnumSource(value = BusbarType.class, names = {"L3", "L3N"})
    void addBusbarAcceptsTheThreePhaseTypes(BusbarType type) {
        PanelContent c = withRails(content(), rail(10, 150, d(20, 0, 2), d(21, 1, 2)));
        assertThat(busbars(run(c, BusbarCommands.addBusbar(id(60), type, id(20)))).get(0).type()).isEqualTo(type);
    }

    // ---- updateBusbar ----

    @Test
    void shrinkingAndGrowingTheCountWithinTheFreeAdjacentDevicesKeepsTheWires() {
        PanelContent w = busbarWorld();
        CommandResult.Applied small = runResult(w, BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withCount(2)));
        assertThat(busbars(small.content()).get(0).count()).isEqualTo(2);
        assertThat(small.removedWires()).isZero();
        PanelContent big = run(w, BusbarCommands.updateBusbar(id(60), BusbarCommands.BusbarPatch.none().withCount(4)));
        assertThat(busbars(big).get(0).count()).isEqualTo(4);
        assertThat(PanelValidator.validateContent(big)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 0, 5, -1})
    void updateBusbarRejectsACountBelowTwoOrBeyondTheFreeAdjacentDevices(int count) {
        assertThat(rejection(busbarWorld(), BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withCount(count)))).isEqualTo(Rejection.BUSBAR_RANGE);
    }

    @Test
    void aBusbarCannotGrowOverDevicesCoveredByAnotherBusbar() {
        PanelContent c = withRails(content(), rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 3, 2)),
                List.of(busbar(60, BusbarType.L, 20, 2), busbar(61, BusbarType.L, 22, 2))));
        assertThat(rejection(c, BusbarCommands.updateBusbar(id(60), BusbarCommands.BusbarPatch.none().withCount(3))))
                .isEqualTo(Rejection.BUSBAR_RANGE);
    }

    @Test
    void lnToLDeletesTheWiresOnFeedNOnlyAndReportsThem() {
        CommandResult.Applied res = runResult(busbarWorld(), BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withType(BusbarType.L)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(wireIds(res.content())).containsExactly(id(30), id(32));
        assertThat(busbars(res.content()).get(0).type()).isEqualTo(BusbarType.L);
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void lToLnRemovesNothing() {
        PanelContent asL = run(busbarWorld(), BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withType(BusbarType.L)));
        assertThat(runResult(asL, BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withType(BusbarType.LN))).removedWires()).isZero();
    }

    @Test
    void anUnchangedBusbarPatchIsANoOpAndAnUnknownBusbarIsRejected() {
        PanelContent w = busbarWorld();
        assertThat(run(w, BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withType(BusbarType.LN).withCount(3)))).isSameAs(w);
        assertThat(rejection(w, BusbarCommands.updateBusbar(id(99), BusbarCommands.BusbarPatch.none().withCount(2))))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void theColourChangesWithoutTouchingWires() {
        PanelContent w = busbarWorld();
        PanelContent out = run(w, BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withColour(ItemColour.GREEN_YELLOW)));
        assertThat(busbars(out).get(0).colour()).isEqualTo(ItemColour.GREEN_YELLOW);
        assertThat(out.wires()).isSameAs(w.wires());
    }

    /** Feed roles per type in drawing order, written out from panel-domain (never read from the model under test). */
    private static final Map<BusbarType, List<Integer>> SPEC_FEEDS = Map.of(
            BusbarType.L, List.of(0),
            BusbarType.LN, List.of(0, 1),
            BusbarType.L3, List.of(0, 2, 3),
            BusbarType.L3N, List.of(0, 2, 3, 1));

    /** A busbar of {@code type} over 3 devices with a wire on every feed of that type (wire 30 + role). */
    private static PanelContent typedWorld(BusbarType type) {
        PanelContent c = new PanelContent(40, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3, 4, 5)),
                List.of(), List.of(), List.of(),
                List.of(rail(10, 150, List.of(dev(20, 0, 1, 2), dev(21, 1, 1, 2), dev(22, 2, 1, 2)),
                        List.of(busbar(60, type, 20, 3)))),
                List.of());
        for (int role : SPEC_FEEDS.get(type)) {
            c = withAuto(c, 30 + role, cw(2 + role), feed(60, role));
        }
        // a wire on a device pole is never touched
        return withAuto(c, 40, cw(2), out(20, 0));
    }

    /** Every ordered pair of different types with the feed roles whose wires the change must delete (panel-domain). */
    static Stream<Arguments> typePairs() {
        return Stream.of(
                Arguments.of(BusbarType.L, BusbarType.LN, List.of()),
                Arguments.of(BusbarType.L, BusbarType.L3, List.of()),
                Arguments.of(BusbarType.L, BusbarType.L3N, List.of()),
                Arguments.of(BusbarType.LN, BusbarType.L, List.of(1)),
                Arguments.of(BusbarType.LN, BusbarType.L3, List.of(1)),
                Arguments.of(BusbarType.LN, BusbarType.L3N, List.of()),
                Arguments.of(BusbarType.L3, BusbarType.L, List.of(2, 3)),
                Arguments.of(BusbarType.L3, BusbarType.LN, List.of(2, 3)),
                Arguments.of(BusbarType.L3, BusbarType.L3N, List.of()),
                Arguments.of(BusbarType.L3N, BusbarType.L, List.of(1, 2, 3)),
                Arguments.of(BusbarType.L3N, BusbarType.LN, List.of(2, 3)),
                Arguments.of(BusbarType.L3N, BusbarType.L3, List.of(1)));
    }

    @Test
    void theModelFeedsMatchTheSpecTable() {
        for (BusbarType type : BusbarType.values()) {
            assertThat(type.feeds()).as(type.name()).containsExactlyElementsOf(SPEC_FEEDS.get(type));
        }
        assertThat(SPEC_FEEDS).hasSameSizeAs(BusbarType.values());
    }

    @Test
    void theSpecPairTableCoversEveryOrderedPairOnce() {
        assertThat(typePairs().map(a -> a.get()[0] + "->" + a.get()[1])).hasSize(12).doesNotHaveDuplicates();
    }

    @ParameterizedTest(name = "{0} -> {1} drops roles {2}")
    @MethodSource("typePairs")
    void aTypeChangeDeletesExactlyTheWiresOnTheRolesTheNewTypeLacks(BusbarType from, BusbarType to,
                                                                    List<Integer> lost) {
        PanelContent before = typedWorld(from);
        CommandResult.Applied res = runResult(before, BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withType(to)));
        assertThat(busbars(res.content()).get(0).type()).isEqualTo(to);
        assertThat(res.removedWires()).isEqualTo(lost.size());
        List<String> expected = new ArrayList<>(SPEC_FEEDS.get(from).stream().filter(r -> !lost.contains(r))
                .map(r -> id(30 + r)).toList());
        expected.add(id(40));
        assertThat(wireIds(res.content())).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
        // the original is untouched, so undo can swap the reference back
        assertThat(busbars(before).get(0).type()).isEqualTo(from);
        assertThat(before.wires()).hasSize(SPEC_FEEDS.get(from).size() + 1);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("typePairs")
    void aTypeChangeReportsRephasingExactlyWhenEitherTypeIsThreePhase(BusbarType from, BusbarType to) {
        Set<BusbarType> threePhase = Set.of(BusbarType.L3, BusbarType.L3N);
        CommandResult.Applied res = runResult(typedWorld(from), BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withType(to)));
        assertThat(res.rephasedBusbar()).isEqualTo(threePhase.contains(from) || threePhase.contains(to));
    }

    @Test
    void aWiderTypeDeletesNothing() {
        for (BusbarType[] pair : new BusbarType[][] {{BusbarType.L, BusbarType.L3}, {BusbarType.L, BusbarType.L3N},
                {BusbarType.LN, BusbarType.L3N}, {BusbarType.L3, BusbarType.L3N}}) {
            CommandResult.Applied res = runResult(typedWorld(pair[0]), BusbarCommands.updateBusbar(id(60),
                    BusbarCommands.BusbarPatch.none().withType(pair[1])));
            assertThat(res.removedWires()).isZero();
            assertThat(res.content().wires()).hasSize(SPEC_FEEDS.get(pair[0]).size() + 1);
        }
    }

    // ---- removeBusbar ----

    @Test
    void removingABusbarDeletesTheWiresOnBothFeeds() {
        CommandResult.Applied res = runResult(busbarWorld(), BusbarCommands.removeBusbar(id(60)));
        assertThat(res.removedWires()).isEqualTo(2);
        assertThat(busbars(res.content())).isEmpty();
        assertThat(wireIds(res.content())).containsExactly(id(32));
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void removeBusbarRejectsAnUnknownBusbar() {
        assertThat(rejection(busbarWorld(), BusbarCommands.removeBusbar(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- cascades from element removal ----

    @Test
    void deletingTheLastCoveredDeviceReducesTheCountByOne() {
        CommandResult.Applied res = runResult(busbarWorld(), ElementCommands.removeElement(id(22)));
        assertThat(busbars(res.content()).get(0)).extracting(Busbar::count, Busbar::firstElementId)
                .containsExactly(2, id(20));
        assertThat(res.removedWires()).isEqualTo(1); // W32 on d22 only
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void deletingTheAnchorMovesTheAnchorToTheNextCoveredDeviceAndKeepsTheFeedWires() {
        CommandResult.Applied res = runResult(busbarWorld(), ElementCommands.removeElement(id(20)));
        assertThat(busbars(res.content()).get(0)).extracting(Busbar::count, Busbar::firstElementId)
                .containsExactly(2, id(21));
        assertThat(wireIds(res.content())).containsExactly(id(30), id(31), id(32));
    }

    @Test
    void deletingAMiddleCoveredDeviceReducesTheCountByOne() {
        PanelContent out = run(busbarWorld(), ElementCommands.removeElement(id(21)));
        assertThat(busbars(out).get(0)).extracting(Busbar::count, Busbar::firstElementId).containsExactly(2, id(20));
    }

    @Test
    void aBusbarLeftWithFewerThanTwoDevicesIsDeletedWithTheWiresOnItsFeeds() {
        PanelContent two = run(busbarWorld(), BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withCount(2)));
        CommandResult.Applied res = runResult(two, ElementCommands.removeElement(id(21)));
        assertThat(busbars(res.content())).isEmpty();
        assertThat(res.removedWires()).isEqualTo(2);
        assertThat(wireIds(res.content())).containsExactly(id(32));
    }

    @Test
    void deletingTheAnchorOfATwoDeviceBusbarDeletesTheBusbarToo() {
        PanelContent two = run(busbarWorld(), BusbarCommands.updateBusbar(id(60),
                BusbarCommands.BusbarPatch.none().withCount(2)));
        PanelContent out = run(two, ElementCommands.removeElement(id(20)));
        assertThat(busbars(out)).isEmpty();
        assertThat(wireIds(out)).containsExactly(id(32));
    }

    @Test
    void deletingAnUncoveredDeviceLeavesTheBusbarObjectUntouched() {
        PanelContent w = busbarWorld();
        PanelContent out = run(w, ElementCommands.removeElement(id(23)));
        assertThat(busbars(out).get(0)).isSameAs(busbars(w).get(0));
    }

    @Test
    void removeElementIsPureTheSourceKeepsItsBusbar() {
        PanelContent w = busbarWorld();
        run(w, ElementCommands.removeElement(id(21)));
        assertThat(busbars(w).get(0).count()).isEqualTo(3);
    }

    @Test
    void clashingBusbarsAreBothAdjustedWhenTheSharedDeviceIsDeleted() {
        // d20..d24 at 0..4; A anchored d20 over 3 (d20..d22); B anchored d22 over 3. Clash on d22.
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3)),
                List.of(outputCable(4, 5)), List.of(), List.of(),
                List.of(rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 3, 2), d(24, 4, 2)),
                        List.of(busbar(60, BusbarType.LN, 20, 3), busbar(61, BusbarType.LN, 22, 3)))),
                List.of());
        c = withAuto(c, 30, cw(2), feed(61, 0));
        c = withAuto(c, 31, cw(3), feed(61, 1));
        c = withAuto(c, 32, out(22, 0), cw(5));
        CommandResult.Applied res = runResult(c, ElementCommands.removeElement(id(22)));
        assertThat(busbars(res.content())).extracting(Busbar::id, Busbar::count, Busbar::firstElementId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(id(60), 2, id(20)),
                        org.assertj.core.groups.Tuple.tuple(id(61), 2, id(23)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(wireIds(res.content())).containsExactly(id(30), id(31));
    }

    @Test
    void aClashingBusbarLeftWithOneDeviceIsDroppedWithItsFeedWiresAndThePoleWireAllReported() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3)),
                List.of(outputCable(4, 5)), List.of(), List.of(),
                List.of(rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 3, 2), d(24, 4, 2)),
                        List.of(busbar(60, BusbarType.LN, 20, 3), busbar(61, BusbarType.LN, 22, 2)))),
                List.of());
        c = withAuto(c, 30, cw(2), feed(61, 0));
        c = withAuto(c, 31, cw(3), feed(61, 1));
        c = withAuto(c, 32, out(22, 0), cw(5));
        CommandResult.Applied res = runResult(c, ElementCommands.removeElement(id(22)));
        assertThat(busbars(res.content())).extracting(Busbar::id, Busbar::count, Busbar::firstElementId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(id(60), 2, id(20)));
        assertThat(res.removedWires()).isEqualTo(3);
        assertThat(res.content().wires()).isEmpty();
        // the source content is untouched (undo restores both busbars and every wire)
        assertThat(busbars(c)).extracting(Busbar::count).containsExactly(3, 2);
        assertThat(c.wires()).hasSize(3);
    }

    @Test
    void theAnchorNeverMovesOntoAnAtsAndABusbarWithNoDeviceLeftGoesAway() {
        PanelContent withBlock = withRails(content(), rail(10, 150, List.of(d(20, 0, 2)), List.of(block(40, 1, 2)),
                List.of(busbar(61, BusbarType.L, 20, 2))));
        assertThat(busbars(run(withBlock, ElementCommands.removeElement(id(20))))).isEmpty();
        PanelContent withAts = withRails(content(), rail(10, 150, List.of(d(20, 0, 2), ats(21, 1, 2, 1), d(22, 3, 2),
                d(23, 4, 2)), List.of(busbar(61, BusbarType.L, 20, 4))));
        PanelContent out = run(withAts, ElementCommands.removeElement(id(20)));
        for (Busbar b : busbars(out)) {
            assertThat(elementOf(out, Integer.parseInt(b.firstElementId().substring(b.firstElementId().length() - 12))))
                    .isInstanceOf(Device.class);
        }
    }

    // ---- move / remove rail / sidesSwapped / copy ----

    @Test
    void movingTheAnchorToAnotherRailMovesTheBusbarWithItInTheSameCommand() {
        PanelContent out = run(busbarWorld(), ElementCommands.moveItem(id(20), id(11), 0));
        assertThat(busbars(out)).isEmpty();
        assertThat(out.rails().get(1).busbars()).extracting(Busbar::id).containsExactly(id(60));
        assertThat(wireIds(out)).containsExactly(id(30), id(31), id(32));
        assertThat(diagonalWires(out)).isEmpty(); // the feed wires follow the moved feeds
        assertThat(layout(out).busbars().get(id(60)).railIndex()).isEqualTo(1);
    }

    @Test
    void movingACoveredNonAnchorDeviceKeepsTheBusbarOnItsRail() {
        PanelContent out = run(busbarWorld(), ElementCommands.moveItem(id(21), id(11), 5));
        assertThat(busbars(out)).extracting(Busbar::id).containsExactly(id(60));
        assertThat(out.rails().get(1).busbars()).isEmpty();
    }

    @Test
    void movingTheAnchorWithinTheRailKeepsBusbarsOrderedByAnchorOffset() {
        PanelContent c = withRails(content(), rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 4, 2), d(23, 5, 2)),
                List.of(busbar(60, BusbarType.L, 20, 2), busbar(61, BusbarType.L, 22, 2))));
        PanelContent out = run(c, ElementCommands.moveItem(id(20), id(10), 8));
        assertThat(busbars(out)).extracting(Busbar::id).containsExactly(id(61), id(60));
    }

    @Test
    void movingAnAnchorIntoARailWithTheMaximumBusbarsIsALimitAndANonAnchorIsNot() {
        List<Element> elements = IntStream.range(0, 59).mapToObj(i -> (Element) dev(200 + i, i, 1, 2)).toList();
        List<Busbar> thirty = IntStream.range(0, Limits.MAX_BUSBARS_PER_RAIL)
                .mapToObj(i -> busbar(300 + i, BusbarType.L, 200 + 2 * i, 2)).toList();
        PanelContent full = EditorFixtures.withWidth(withRails(content(),
                rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2)), List.of(busbar(60, BusbarType.L, 20, 2))),
                rail(11, 100, elements, thirty)), 60);
        CommandResult.Rejected r = rejected(full, ElementCommands.moveItem(id(20), id(11), 59));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("busbars");
        assertThat(ElementCommands.moveItem(id(21), id(11), 59).apply(full).ok()).isTrue();
    }

    @Test
    void movingTheAnchorIntoARailOneBelowTheLimitCarriesTheBusbar() {
        List<Element> elements = IntStream.range(0, 59).mapToObj(i -> (Element) dev(200 + i, i, 1, 2)).toList();
        List<Busbar> twentyNine = IntStream.range(0, Limits.MAX_BUSBARS_PER_RAIL - 1)
                .mapToObj(i -> busbar(300 + i, BusbarType.L, 200 + 2 * i, 2)).toList();
        PanelContent room = EditorFixtures.withWidth(withRails(content(),
                rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2)), List.of(busbar(60, BusbarType.L, 20, 2))),
                rail(11, 100, elements, twentyNine)), 60);
        PanelContent out = run(room, ElementCommands.moveItem(id(20), id(11), 59));
        assertThat(out.rails().get(1).busbars()).hasSize(Limits.MAX_BUSBARS_PER_RAIL);
        assertThat(busbars(out)).isEmpty();
    }

    @Test
    void removingARailDeletesItsBusbarsAndTheWiresOnTheirFeeds() {
        CommandResult.Applied res = runResult(busbarWorld(), RailCommands.removeRail(id(10)));
        assertThat(res.content().rails()).extracting(Rail::id).containsExactly(id(11));
        assertThat(res.removedWires()).isEqualTo(3); // 2 feed wires + W32 on d22
        assertThat(res.content().wires()).isEmpty();
        assertThat(runResult(busbarWorld(), RailCommands.removeRail(id(11))).removedWires()).isZero();
    }

    @Test
    void togglingSidesSwappedOnACoveredDeviceAppliesToAllDevicesOfTheBusbar() {
        PanelContent out = run(busbarWorld(), ElementCommands.updateElement(id(21), patch().withSidesSwapped(true)));
        assertThat(out.rails().get(0).elements().stream().map(Element::sidesSwapped).toList())
                .containsExactly(true, true, true, false);
        assertThat(PanelValidator.validateContent(out)).isEmpty();
        assertThat(app.electrical.core.geometry.Terminals.endpointDirection(layout(out), feed(60, 0)))
                .contains(app.electrical.core.geometry.Direction.DOWN);
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void togglingSidesSwappedBackAppliesToAllCoveredDevicesAgain() {
        PanelContent swapped = run(busbarWorld(), ElementCommands.updateElement(id(21), patch().withSidesSwapped(true)));
        PanelContent back = run(swapped, ElementCommands.updateElement(id(20), patch().withSidesSwapped(false)));
        assertThat(back.rails().get(0).elements().stream().map(Element::sidesSwapped).toList())
                .containsExactly(false, false, false, false);
    }

    @Test
    void togglingSidesSwappedOnAnUncoveredDeviceChangesOnlyThatDevice() {
        PanelContent out = run(busbarWorld(), ElementCommands.updateElement(id(23), patch().withSidesSwapped(true)));
        assertThat(out.rails().get(0).elements().stream().map(Element::sidesSwapped).toList())
                .containsExactly(false, false, false, true);
    }

    @Test
    void reducingThePolesOfACoveredDeviceLeavesTheBusbarAndItsWires() {
        CommandResult.Applied res = runResult(busbarWorld(), ElementCommands.updateElement(id(21), patch().withPoleCount(1)));
        assertThat(res.removedWires()).isZero();
        assertThat(busbars(res.content())).hasSize(1);
    }

    @Test
    void copyNeverCopiesBusbars() {
        PanelContent w = busbarWorld();
        PanelContent out = run(w, ElementCommands.copyItem(id(20), id(70), new ElementCommands.CopyTarget.OnRail(id(11)), 0));
        assertThat(out.rails().get(1).elements()).extracting(Element::id).containsExactly(id(70));
        assertThat(out.rails().get(1).busbars()).isEmpty();
        assertThat(busbars(out)).extracting(Busbar::id).containsExactly(id(60));
        assertThat(out.wires()).hasSize(3);
    }

    @Test
    void aBusbarIdIsTakenSoAnElementWithThatIdIsADuplicate() {
        assertThat(rejection(busbarWorld(), ElementCommands.addElement(id(11), dev(60, 0, 1, 1))))
                .isEqualTo(Rejection.DUPLICATE_ID);
    }

    // ---- Busbars queries ----

    private static Rail mixed() {
        return rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 4, 2), ats(24, 5, 2, 1), d(25, 8, 2)),
                List.of(block(40, 7, 2)), List.of());
    }

    @Test
    void maxCountCountsTheAdjacentFreeDevicesFromTheAnchor() {
        assertThat(Busbars.maxCount(mixed(), id(20))).isEqualTo(3);
        assertThat(Busbars.maxCount(mixed(), id(21))).isEqualTo(2);
    }

    @Test
    void maxCountIsOneForALoneDeviceAndZeroForAnAtsABlockAnUnknownIdOrACoilDevice() {
        assertThat(Busbars.maxCount(mixed(), id(25))).isEqualTo(1);
        assertThat(Busbars.maxCount(mixed(), id(24))).isZero();
        assertThat(Busbars.maxCount(mixed(), id(40))).isZero();
        assertThat(Busbars.maxCount(mixed(), id(99))).isZero();
        Rail coil = rail(10, 150, EditorFixtures.device(20, 0, 1, app.electrical.core.model.DeviceStyle.CONTACTOR, 2));
        assertThat(Busbars.maxCount(coil, id(20))).isZero();
    }

    @Test
    void maxCountStopsAtADeviceWithAnotherSidesSwapped() {
        Rail r = rail(10, 150, d(20, 0, 2), d(21, 1, 2), EditorFixtures.swapped(dev(22, 2, 1, 2)));
        assertThat(Busbars.maxCount(r, id(20))).isEqualTo(2);
    }

    @Test
    void maxCountStopsAtDevicesCoveredByAnotherBusbarAndIsZeroForACoveredAnchor() {
        Rail r = rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2), d(23, 3, 2)),
                List.of(busbar(60, BusbarType.L, 22, 2)));
        assertThat(Busbars.maxCount(r, id(20))).isEqualTo(2);
        assertThat(Busbars.maxCount(r, id(22))).isZero();
        assertThat(Busbars.maxCount(r, id(22), id(60))).isEqualTo(2); // the busbar itself is ignored
    }

    @Test
    void maxCountIsCappedAtSixty() {
        Rail many = rail(10, 150, IntStream.range(0, 60).mapToObj(i -> (Element) dev(100 + i, i, 1, 2)).toList(),
                List.of());
        assertThat(Busbars.maxCount(many, id(100))).isEqualTo(60);
    }

    @Test
    void coveringFindsTheBusbarCoveringADeviceAndNothingForAnUncoveredOne() {
        Rail r = rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2)), List.of(busbar(60, BusbarType.L, 20, 2)));
        assertThat(Busbars.covering(r, id(21))).get().extracting(c -> c.busbar().id()).isEqualTo(id(60));
        assertThat(Busbars.covering(r, id(20))).isPresent();
        assertThat(Busbars.covering(r, id(22))).isEmpty();
    }

    // ---- live issues ----

    private static List<BusbarIssues.Kind> issues(Rail r, Busbar b) {
        Rail withBar = new Rail(r.id(), r.spacingTenths(), r.elements(), r.terminalBlocks(), List.of(b));
        return BusbarIssues.live(withRails(content(), withBar)).getOrDefault(b.id(), List.of());
    }

    @Test
    void aValidBusbarHasNoIssues() {
        Rail r = rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2)), List.of(busbar(60, BusbarType.LN, 20, 2)));
        assertThat(BusbarIssues.live(withRails(content(), r))).isEmpty();
    }

    @Test
    void liveIssuesReportEachKindOfProblem() {
        Rail m = mixed();
        assertThat(issues(m, busbar(60, BusbarType.L, 99, 2))).containsExactly(BusbarIssues.Kind.ANCHOR_MISSING);
        assertThat(issues(m, busbar(60, BusbarType.L, 24, 2))).containsExactly(BusbarIssues.Kind.ANCHOR_ATS);
        assertThat(issues(m, busbar(60, BusbarType.L, 20, 1))).containsExactly(BusbarIssues.Kind.COUNT);
        assertThat(issues(m, busbar(60, BusbarType.L, 20, 61))).containsExactly(BusbarIssues.Kind.COUNT);
        assertThat(issues(m, busbar(60, BusbarType.L, 25, 3))).containsExactly(BusbarIssues.Kind.TOO_FEW);
        assertThat(issues(m, busbar(60, BusbarType.L, 23, 2))).containsExactly(BusbarIssues.Kind.NOT_DEVICE);
        assertThat(issues(m, busbar(60, BusbarType.L, 20, 4))).containsExactly(BusbarIssues.Kind.GAP);
    }

    @Test
    void aCoilAnchorAndACoilDeviceInsideAreReported() {
        Rail coilAnchor = rail(10, 150, EditorFixtures.device(20, 0, 1, app.electrical.core.model.DeviceStyle.CONTACTOR, 2),
                d(21, 1, 2));
        assertThat(issues(coilAnchor, busbar(60, BusbarType.L, 20, 2))).containsExactly(BusbarIssues.Kind.ANCHOR_COIL);
        Rail coilInside = rail(10, 150, d(20, 0, 2), EditorFixtures.device(21, 1, 1,
                app.electrical.core.model.DeviceStyle.IMPULSE_RELAY, 1));
        assertThat(issues(coilInside, busbar(60, BusbarType.L, 20, 2))).containsExactly(BusbarIssues.Kind.COIL_DEVICE);
    }

    @Test
    void mixedSidesAreReported() {
        Rail r = rail(10, 150, d(20, 0, 2), EditorFixtures.swapped(dev(21, 1, 1, 2)));
        assertThat(issues(r, busbar(60, BusbarType.L, 20, 2))).containsExactly(BusbarIssues.Kind.MIXED_SWAP);
    }

    @Test
    void aDeviceCoveredTwiceIsReportedOnTheLaterBusbarOnly() {
        Rail r = rail(10, 150, List.of(d(20, 0, 2), d(21, 1, 2), d(22, 2, 2)),
                List.of(busbar(60, BusbarType.L, 20, 2), busbar(61, BusbarType.L, 21, 2)));
        assertThat(BusbarIssues.live(withRails(content(), r))).containsOnlyKeys(id(61));
        assertThat(BusbarIssues.live(withRails(content(), r)).get(id(61))).containsExactly(BusbarIssues.Kind.OVERLAP);
    }

    @Test
    void anL3BusbarCountsTheDevicesWhoseNeutralStaysUnjoined() {
        Rail r = rail(10, 150, List.of(d(20, 0, 1), d(21, 1, 2), d(22, 2, 4), d(23, 3, 3)),
                List.of(busbar(60, BusbarType.L3, 20, 4)));
        assertThat(BusbarIssues.unjoinedNeutrals(r, r.busbars().get(0))).isEqualTo(2);
        Rail withN = rail(10, 150, r.elements(), List.of(busbar(60, BusbarType.L3N, 20, 4)));
        assertThat(BusbarIssues.unjoinedNeutrals(withN, withN.busbars().get(0))).isZero();
        Rail ln = rail(10, 150, r.elements(), List.of(busbar(60, BusbarType.LN, 20, 4)));
        assertThat(BusbarIssues.unjoinedNeutrals(ln, ln.busbars().get(0))).isZero();
    }
}
