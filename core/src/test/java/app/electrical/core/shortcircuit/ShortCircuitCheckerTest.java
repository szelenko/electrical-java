package app.electrical.core.shortcircuit;

import static app.electrical.core.support.Panels.accessory;
import static app.electrical.core.support.Panels.ats;
import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.block;
import static app.electrical.core.support.Panels.breaker;
import static app.electrical.core.support.Panels.busbar;
import static app.electrical.core.support.Panels.cableWire;
import static app.electrical.core.support.Panels.coil;
import static app.electrical.core.support.Panels.device;
import static app.electrical.core.support.Panels.feed;
import static app.electrical.core.support.Panels.id;
import static app.electrical.core.support.Panels.in;
import static app.electrical.core.support.Panels.out;
import static app.electrical.core.support.Panels.rail;
import static app.electrical.core.support.Panels.source;
import static app.electrical.core.support.Panels.src;
import static app.electrical.core.support.Panels.swapped;
import static app.electrical.core.support.Panels.tb;
import static app.electrical.core.support.Panels.wire;
import static app.electrical.core.support.Panels.withRails;
import static app.electrical.core.support.Panels.withRows;
import static app.electrical.core.support.Panels.withWires;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Wire;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ShortCircuitCheckerTest {

    private static PanelContent on(Rail rail, Wire... wires) {
        return withWires(withRails(base(), rail), wires);
    }

    private static PanelContent on(List<Element> elements, Wire... wires) {
        return on(rail(1, elements.toArray(Element[]::new)), wires);
    }

    private static List<ShortCircuit> check(PanelContent content) {
        return ShortCircuitChecker.check(content);
    }

    private static void assertShort(PanelContent content, int... sources) {
        List<String> expected = java.util.Arrays.stream(sources).mapToObj(Panels::src).sorted().toList();
        assertThat(check(content)).as("short circuit between %s", expected).anySatisfy(
                group -> assertThat(group.sources()).containsExactlyElementsOf(expected));
    }

    private static void assertNoShort(PanelContent content) {
        assertThat(check(content)).isEmpty();
    }

    private static final class Panels {
        static String src(int n) {
            return app.electrical.core.support.Panels.src(n);
        }
    }

    @Nested
    class Wires {
        @Test
        void noWiresMeansNoShortCircuit() {
            assertNoShort(base());
        }

        @Test
        void aWireJoiningTwoSourcesIsAShortCircuit() {
            PanelContent content = withWires(base(), wire(100, source(1), source(2)));

            assertThat(check(content)).containsExactly(
                    new ShortCircuit(List.of(src(1), src(2)), List.of(id(100))));
        }

        @Test
        void aWireFromASourceToAnUnconnectedTerminalIsNotAShortCircuit() {
            assertNoShort(on(List.of(breaker(10, 0, 1, 1)), wire(100, source(1), in(10, 0))));
        }

        @Test
        void aSourceWiredToItselfIsNotAShortCircuit() {
            assertNoShort(withWires(base(), wire(100, source(1), source(1))));
        }

        @Test
        void wiresJoinTransitively() {
            PanelContent chained = withWires(base(), wire(100, source(1), source(2)), wire(101, source(2), source(3)));
            assertThat(check(chained)).singleElement().satisfies(g -> {
                assertThat(g.sources()).containsExactly(src(1), src(2), src(3));
                assertThat(g.wireIds()).containsExactly(id(100), id(101));
            });
        }

        @Test
        void independentGroupsAreReportedSeparatelyAndSortedBySource() {
            PanelContent content = withWires(base(), wire(101, source(3), source(4)), wire(100, source(1), source(2)));

            assertThat(check(content)).containsExactly(
                    new ShortCircuit(List.of(src(1), src(2)), List.of(id(100))),
                    new ShortCircuit(List.of(src(3), src(4)), List.of(id(101))));
        }

        @Test
        void wireOutsideTheShortCircuitGroupIsNotListed() {
            PanelContent content = withWires(base(), wire(100, source(1), source(2)),
                    wire(101, source(3), cableWire(999)));

            assertThat(check(content)).singleElement().satisfies(g -> assertThat(g.wireIds()).containsExactly(id(100)));
        }
    }

    @Nested
    class Devices {
        private PanelContent sourceThrough(boolean on, boolean... transit) {
            return on(List.of(device(10, 0, 1, on, transit)), wire(100, source(1), in(10, 0)),
                    wire(101, out(10, 0), source(2)));
        }

        @Test
        void deviceThatIsOnConducts() {
            assertShort(sourceThrough(true, false), 1, 2);
        }

        @Test
        void deviceThatIsOffBlocks() {
            assertNoShort(sourceThrough(false, false));
        }

        @Test
        void transitPoleConductsWhenTheDeviceIsOff() {
            assertShort(sourceThrough(false, true), 1, 2);
        }

        @Test
        void onlyTheTransitPoleConductsWhenOff() {
            PanelContent content = on(List.of(device(10, 0, 1, false, false, true)),
                    wire(100, source(1), in(10, 0)), wire(101, out(10, 0), source(2)),
                    wire(102, source(3), in(10, 1)), wire(103, out(10, 1), source(4)));

            assertThat(check(content)).singleElement().satisfies(g -> assertThat(g.sources())
                    .containsExactly(src(3), src(4)));
        }

        @Test
        void polesAreIndependentConductors() {
            PanelContent content = on(List.of(device(10, 0, 1, true, false, false)),
                    wire(100, source(1), in(10, 0)), wire(101, out(10, 1), source(2)));

            assertNoShort(content);
        }

        @Test
        void contactorCoilTerminalsConductNothing() {
            PanelContent content = on(List.of(device(10, 0, 1, DeviceStyle.CONTACTOR, true, 2)),
                    wire(100, source(1), coil(10, 0)), wire(101, source(2), coil(10, 1)));

            assertNoShort(content);
        }

        @Test
        void twoSourcesWiredToTheSameCoilTerminalAreAShortCircuit() {
            PanelContent content = on(List.of(device(10, 0, 1, DeviceStyle.CONTACTOR, true, 2)),
                    wire(100, source(1), coil(10, 0)), wire(101, source(2), coil(10, 0)));

            assertShort(content, 1, 2);
        }

        @Test
        void coilDoesNotJoinThePowerContacts() {
            PanelContent content = on(List.of(device(10, 0, 1, DeviceStyle.CONTACTOR, true, 2)),
                    wire(100, source(1), coil(10, 0)), wire(101, source(2), in(10, 0)));

            assertNoShort(content);
        }

        @Test
        void accessoryTerminalsConductNothing() {
            PanelContent content = on(List.of(accessory(10, 0, 2, AccessoryType.SPD, 1)),
                    wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 3)),
                    wire(102, source(3), out(10, 4)));

            assertNoShort(content);
        }

        @Test
        void accessoryJoinsWhenTwoSourcesAreWiredToTheSameTerminal() {
            PanelContent content = on(List.of(accessory(10, 0, 3, AccessoryType.SOCKET, 0)),
                    wire(100, source(1), in(10, 4)), wire(101, source(2), in(10, 4)));

            assertShort(content, 1, 2);
        }
    }

    @Nested
    class TerminalBlocks {
        @Test
        void allContactsOfARailBlockAreJoined() {
            PanelContent content = withWires(withRails(base(),
                    rail(1, List.of(), List.of(block(700, 0, 1, 4)), List.of())),
                    wire(100, source(1), tb(700, 0, ContactSide.LEFT)),
                    wire(101, source(2), tb(700, 3, ContactSide.RIGHT)));

            assertShort(content, 1, 2);
        }

        @Test
        void contactSideIsIgnored() {
            PanelContent content = withWires(withRows(base(), List.of(block(700, 0, 1, 2)), List.of()),
                    wire(100, source(1), tb(700, 1, ContactSide.TOP)),
                    wire(101, source(2), tb(700, 1, ContactSide.BOTTOM)));

            assertShort(content, 1, 2);
        }

        @Test
        void bothTerminalRowsAreBars() {
            PanelContent content = withWires(withRows(base(), List.of(block(700, 0, 1, 2)),
                    List.of(block(701, 0, 1, 2))),
                    wire(100, source(1), tb(700, 0, ContactSide.TOP)),
                    wire(101, source(2), tb(700, 1, ContactSide.BOTTOM)),
                    wire(102, source(3), tb(701, 0, ContactSide.TOP)),
                    wire(103, source(4), tb(701, 1, ContactSide.BOTTOM)));

            assertThat(check(content)).extracting(ShortCircuit::sources)
                    .containsExactly(List.of(src(1), src(2)), List.of(src(3), src(4)));
        }

        @Test
        void separateBlocksAreNotJoined() {
            PanelContent content = withWires(withRows(base(), List.of(block(700, 0, 1, 2), block(701, 1, 1, 2)),
                    List.of()),
                    wire(100, source(1), tb(700, 0, ContactSide.TOP)),
                    wire(101, source(2), tb(701, 0, ContactSide.TOP)));

            assertNoShort(content);
        }

        @Test
        void aBlockLinksDevicesIntoOneGroup() {
            PanelContent content = withWires(withRails(base(), rail(1, List.of(breaker(10, 0, 1, 1)),
                    List.of(block(700, 1, 1, 2)), List.of())),
                    wire(100, source(1), in(10, 0)), wire(101, out(10, 0), tb(700, 0, ContactSide.LEFT)),
                    wire(102, tb(700, 1, ContactSide.RIGHT), source(2)));

            assertShort(content, 1, 2);
        }
    }

    @Nested
    class Busbars {
        private PanelContent busbarOver(BusbarType type, List<Element> elements, Wire... wires) {
            return on(rail(1, elements, List.of(busbar(50, type, 10, elements.size()))), wires);
        }

        private List<Element> singlePoles(int count) {
            return java.util.stream.IntStream.range(0, count)
                    .<Element>mapToObj(i -> breaker(10 + i, i, 1, 1)).toList();
        }

        @Test
        void feedLJoinsTheFirstPoleInputOfEveryCoveredDevice() {
            PanelContent content = busbarOver(BusbarType.L, singlePoles(3), wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), in(12, 0)));

            assertShort(content, 1, 2);
        }

        @Test
        void feedLDoesNotJoinADeviceOutsideTheBusbar() {
            List<Element> elements = new java.util.ArrayList<>(singlePoles(2));
            elements.add(breaker(12, 2, 1, 1));
            PanelContent content = on(rail(1, elements, List.of(busbar(50, BusbarType.L, 10, 2))),
                    wire(100, source(1), feed(50, 0)), wire(101, source(2), in(12, 0)));

            assertNoShort(content);
        }

        @Test
        void feedLDoesNotJoinTheOutputsOfDevicesThatAreOff() {
            List<Element> off = List.of(device(10, 0, 1, false, false), device(11, 1, 1, false, false));
            PanelContent content = busbarOver(BusbarType.L, off, wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), out(11, 0)));

            assertNoShort(content);
        }

        @Test
        void feedNOfLNJoinsThePoleOneInputOfDevicesWithTwoPoles() {
            PanelContent content = busbarOver(BusbarType.LN, List.of(breaker(10, 0, 1, 2), breaker(11, 1, 1, 2)),
                    wire(100, source(1), feed(50, 1)), wire(101, source(2), in(11, 1)));

            assertShort(content, 1, 2);
        }

        @Test
        void feedNOfLNSkipsSinglePoleDevices() {
            PanelContent content = busbarOver(BusbarType.LN, List.of(breaker(10, 0, 1, 1), breaker(11, 1, 1, 2)),
                    wire(100, source(1), feed(50, 1)), wire(101, source(2), in(10, 0)));

            assertNoShort(content);
        }

        @Test
        void feedsLAndNAreNotJoinedToEachOther() {
            PanelContent content = busbarOver(BusbarType.LN, List.of(breaker(10, 0, 1, 2), breaker(11, 1, 1, 2)),
                    wire(100, source(1), feed(50, 0)), wire(101, source(2), feed(50, 1)));

            assertNoShort(content);
        }

        @Test
        void poleTwoAndThreeAreNeverJoinedByAnLNBusbar() {
            PanelContent content = busbarOver(BusbarType.LN, List.of(breaker(10, 0, 1, 4), breaker(11, 1, 1, 4)),
                    wire(100, source(1), feed(50, 0)), wire(101, source(2), in(10, 2)),
                    wire(102, source(3), in(10, 3)));

            assertNoShort(content);
        }

        @Test
        void l3PhasesRotateOverSinglePoleDevices() {
            // device 10 <- L1 (feed 0), 11 <- L2 (feed 2), 12 <- L3 (feed 3), 13 <- L1 again
            List<Element> devices = singlePoles(4);

            assertShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), feed(50, 2)),
                    wire(101, source(2), in(11, 0))), 1, 2);
            assertNoShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), feed(50, 2)),
                    wire(101, source(2), in(10, 0))));
            assertShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), in(13, 0))), 1, 2);
            assertShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), feed(50, 3)),
                    wire(101, source(2), in(12, 0))), 1, 2);
        }

        @Test
        void l3DifferentPhasesOfOneBusbarAreNotJoined() {
            assertNoShort(busbarOver(BusbarType.L3, singlePoles(3), wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), feed(50, 2)), wire(102, source(3), feed(50, 3))));
        }

        @Test
        void l3ThreePoleDeviceTakesThreePhasesAndAdvancesTheCounterByThree() {
            List<Element> devices = List.of(breaker(10, 0, 1, 3), breaker(11, 1, 1, 1));

            assertShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), feed(50, 3)),
                    wire(101, source(2), in(10, 2))), 1, 2);
            // the next device starts again at L1
            assertShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), in(11, 0))), 1, 2);
        }

        @Test
        void l3NTwoPoleDeviceTakesOnePhaseAndTheNeutral() {
            List<Element> devices = List.of(breaker(10, 0, 1, 2), breaker(11, 1, 1, 2));

            assertShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 1)),
                    wire(101, source(2), in(11, 1))), 1, 2);
            // the second device is on L2 (feed 2), the counter advanced by one
            assertShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 2)),
                    wire(101, source(2), in(11, 0))), 1, 2);
        }

        @Test
        void l3NFourPoleDeviceHasPhasesOnPolesZeroToTwoAndNeutralOnPoleThree() {
            List<Element> devices = List.of(breaker(10, 0, 1, 4), breaker(11, 1, 1, 1));

            assertShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 1)),
                    wire(101, source(2), in(10, 3))), 1, 2);
            assertShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 2)),
                    wire(101, source(2), in(10, 1))), 1, 2);
            // k advanced by 3 and wrapped: the next device is on L1 again
            assertShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), in(11, 0))), 1, 2);
        }

        @Test
        void l3NeutralPoleStaysUnjoinedWithoutANeutralFeed() {
            List<Element> devices = List.of(breaker(10, 0, 1, 2), breaker(11, 1, 1, 2));

            // pole 1 of the first device is not joined to anything, so two sources on it do not short
            assertNoShort(busbarOver(BusbarType.L3, devices, wire(100, source(1), in(10, 1)),
                    wire(101, source(2), in(11, 1))));
        }

        @Test
        void fivePolesTakeOnlyThreePhasesAndNoNeutral() {
            List<Element> devices = List.of(breaker(10, 0, 2, 5), breaker(11, 2, 1, 1));

            assertNoShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 1)),
                    wire(101, source(2), in(10, 4))));
            assertNoShort(busbarOver(BusbarType.L3N, devices, wire(100, source(1), feed(50, 1)),
                    wire(101, source(2), in(10, 3))));
        }

        @Test
        void coilDeviceEndsTheCoverageOfTheBusbar() {
            List<Element> elements = List.of(breaker(10, 0, 1, 1), device(11, 1, 1, DeviceStyle.CONTACTOR, true, 2));
            PanelContent content = on(rail(1, elements, List.of(busbar(50, BusbarType.L, 10, 2))),
                    wire(100, source(1), feed(50, 0)), wire(101, source(2), in(11, 0)));

            assertNoShort(content);
        }

        @Test
        void mixedSidesSwappedDoesNotShortenTheCoverage() {
            List<Element> elements = List.of(breaker(10, 0, 1, 1), swapped(breaker(11, 1, 1, 1)));
            PanelContent content = on(rail(1, elements, List.of(busbar(50, BusbarType.L3, 10, 2))),
                    wire(100, source(1), feed(50, 2)), wire(101, source(2), in(11, 0)));

            assertShort(content, 1, 2);
        }

        @Test
        void gapStopsTheCoverage() {
            List<Element> elements = List.of(breaker(10, 0, 1, 1), breaker(11, 2, 1, 1));
            PanelContent content = on(rail(1, elements, List.of(busbar(50, BusbarType.L, 10, 2))),
                    wire(100, source(1), feed(50, 0)), wire(101, source(2), in(11, 0)));

            assertNoShort(content);
        }

        @Test
        void busbarIsAnElectricalNodeOnlyThroughItsFeedsAndDevices() {
            PanelContent content = busbarOver(BusbarType.L, singlePoles(2), wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), feed(50, 0)));

            assertShort(content, 1, 2);
        }
    }

    @Nested
    class AtsSwitches {
        private PanelContent ats(AtsState state, int phases, Wire... wires) {
            return on(List.of(app.electrical.core.support.Panels.ats(10, 0, phases == 3 ? 4 : 2, state, phases)), wires);
        }

        @Test
        void stateAJoinsOutputsToTheAInputs() {
            assertShort(ats(AtsState.A, 1, wire(100, source(1), in(10, 0)), wire(101, out(10, 0), source(2))), 1, 2);
            assertShort(ats(AtsState.A, 1, wire(100, source(1), in(10, 1)), wire(101, out(10, 1), source(2))), 1, 2);
        }

        @Test
        void stateAKeepsTheBInputsApart() {
            assertNoShort(ats(AtsState.A, 1, wire(100, source(1), in(10, 2)), wire(101, out(10, 0), source(2))));
        }

        @Test
        void stateBJoinsOutputsToTheBInputs() {
            assertShort(ats(AtsState.B, 1, wire(100, source(1), in(10, 2)), wire(101, out(10, 0), source(2))), 1, 2);
            assertShort(ats(AtsState.B, 1, wire(100, source(1), in(10, 3)), wire(101, out(10, 1), source(2))), 1, 2);
        }

        @Test
        void stateBKeepsTheAInputsApart() {
            assertNoShort(ats(AtsState.B, 1, wire(100, source(1), in(10, 0)), wire(101, out(10, 0), source(2))));
        }

        @Test
        void stateOffJoinsNothing() {
            assertNoShort(ats(AtsState.OFF, 1, wire(100, source(1), in(10, 0)), wire(101, out(10, 0), source(2))));
            assertNoShort(ats(AtsState.OFF, 1, wire(100, source(1), in(10, 2)), wire(101, out(10, 0), source(2))));
        }

        @Test
        void sourcesAAndBAreNeverJoinedByTheAtsItself() {
            assertNoShort(ats(AtsState.A, 1, wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 2))));
            assertNoShort(ats(AtsState.B, 1, wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 2))));
        }

        @Test
        void outputFedByTwoSourcesThroughAnAtsInStateAJoinsOnlyTheActiveOne() {
            assertShort(ats(AtsState.A, 1, wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 2)),
                    wire(102, out(10, 0), source(3))), 1, 3);
            assertThat(check(ats(AtsState.A, 1, wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 2)),
                    wire(102, out(10, 0), source(3))))).singleElement()
                    .satisfies(g -> assertThat(g.sources()).doesNotContain(src(2)));
        }

        @Test
        void threePhaseStateAJoinsTheExtraPhases() {
            assertShort(ats(AtsState.A, 3, wire(100, source(1), in(10, 4)), wire(101, out(10, 2), source(2))), 1, 2);
            assertShort(ats(AtsState.A, 3, wire(100, source(1), in(10, 5)), wire(101, out(10, 3), source(2))), 1, 2);
            assertNoShort(ats(AtsState.A, 3, wire(100, source(1), in(10, 6)), wire(101, out(10, 2), source(2))));
        }

        @Test
        void threePhaseStateBJoinsTheExtraPhases() {
            assertShort(ats(AtsState.B, 3, wire(100, source(1), in(10, 6)), wire(101, out(10, 2), source(2))), 1, 2);
            assertShort(ats(AtsState.B, 3, wire(100, source(1), in(10, 7)), wire(101, out(10, 3), source(2))), 1, 2);
            assertNoShort(ats(AtsState.B, 3, wire(100, source(1), in(10, 4)), wire(101, out(10, 2), source(2))));
        }

        @Test
        void oneAndThreePhaseOutputsMapToTheSameFirstPair() {
            assertShort(ats(AtsState.A, 3, wire(100, source(1), in(10, 0)), wire(101, out(10, 0), source(2))), 1, 2);
            assertShort(ats(AtsState.A, 3, wire(100, source(1), in(10, 1)), wire(101, out(10, 1), source(2))), 1, 2);
        }
    }

    @Nested
    class InvalidContent {
        @Test
        void wireToUnknownEndpointsDoesNotThrow() {
            PanelContent content = withWires(base(), wire(100, source(1), in(999, 0)),
                    wire(101, tb(998, 5, ContactSide.TOP), feed(997, 9)), wire(102, source(2), cableWire(996)));

            assertNoShort(content);
        }

        @Test
        void busbarWithAMissingAnchorCoversNothing() {
            PanelContent content = on(rail(1, List.of(breaker(10, 0, 1, 1)),
                    List.of(busbar(50, BusbarType.L, 999, 2))), wire(100, source(1), feed(50, 0)),
                    wire(101, source(2), in(10, 0)));

            assertNoShort(content);
        }

        @Test
        void overlappingAndOutOfRangeItemsAreTolerated() {
            PanelContent content = on(List.of(breaker(10, 0, 3, 99), breaker(11, 1, 0, 0), ats(12, -5, 1, AtsState.A, 7)),
                    wire(100, source(1), in(10, 50)), wire(101, out(12, 40), source(2)));

            assertThat(check(content)).isNotNull();
        }

        @Test
        void terminalBlockWithoutContactsAndDuplicateIdsAreTolerated() {
            PanelContent content = withWires(withRows(base(), List.of(block(700, 0, 1, 0), block(700, 3, 1, 5)),
                    List.of()), wire(100, source(1), tb(700, 1, ContactSide.TOP)),
                    wire(100, source(2), tb(700, 2, ContactSide.TOP)));

            assertShort(content, 1, 2);
        }

        @Test
        void duplicateSourceIdsAreOneSource() {
            PanelContent content = withWires(base(), wire(100, source(1), source(1)));

            assertNoShort(content);
        }

        @Test
        void contentWithoutInputCablesHasNoSources() {
            PanelContent content = app.electrical.core.support.Panels.withCables(
                    withWires(base(), wire(100, source(1), source(2))), List.of(), List.of());

            assertNoShort(content);
        }
    }

    @Test
    void endpointNodeKeysIgnoreContactSide() {
        Endpoint left = tb(7, 1, ContactSide.LEFT);
        Endpoint right = tb(7, 1, ContactSide.RIGHT);

        assertThat(left.nodeKey()).isEqualTo(right.nodeKey());
    }
}
