package app.electrical.core.shortcircuit;

import static app.electrical.core.support.Panels.ats;
import static app.electrical.core.support.Panels.accessory;
import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.block;
import static app.electrical.core.support.Panels.breaker;
import static app.electrical.core.support.Panels.busbar;
import static app.electrical.core.support.Panels.coil;
import static app.electrical.core.support.Panels.device;
import static app.electrical.core.support.Panels.feed;
import static app.electrical.core.support.Panels.id;
import static app.electrical.core.support.Panels.in;
import static app.electrical.core.support.Panels.out;
import static app.electrical.core.support.Panels.rail;
import static app.electrical.core.support.Panels.source;
import static app.electrical.core.support.Panels.tb;
import static app.electrical.core.support.Panels.wire;
import static app.electrical.core.support.Panels.withRails;
import static app.electrical.core.support.Panels.withRows;
import static app.electrical.core.support.Panels.withWires;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Element;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import app.electrical.core.support.Panels;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Wire casing = energisation (panel-domain "Styles"): a wire shares a connected component with an input-cable wire. */
class EnergisationTest {

    private static PanelContent on(List<Element> elements, Wire... wires) {
        return withWires(withRails(base(), rail(1, elements.toArray(Element[]::new))), wires);
    }

    private static Set<String> energised(PanelContent content) {
        return Energisation.energisedWires(content);
    }

    private static Set<String> ids(int... wireIds) {
        return Arrays.stream(wireIds).mapToObj(Panels::id).collect(Collectors.toSet());
    }

    @Test
    void aWireFromAnInputCableWireIsEnergised() {
        assertThat(energised(withWires(base(), wire(100, source(1), tb(40, 0, ContactSide.LEFT)))))
                .isEqualTo(ids(100));
    }

    @Test
    void everyInputWireCountsNotOnlyTheFirst() {
        PanelContent c = withWires(base(), wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 1)),
                wire(102, source(3), in(10, 2)), wire(103, source(4), in(10, 3)));

        assertThat(energised(c)).isEqualTo(ids(100, 101, 102, 103));
    }

    @Test
    void aWireDownstreamOfAnOnBreakerIsEnergised() {
        PanelContent c = on(List.of(breaker(10, 0, 1, 1)), wire(100, source(1), in(10, 0)),
                wire(101, out(10, 0), tb(40, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100, 101));
    }

    @Test
    void aWireDownstreamOfAnOffBreakerIsNotEnergised() {
        PanelContent c = on(List.of(device(10, 0, 1, DeviceStyle.BREAKER, false, 1)),
                wire(100, source(1), in(10, 0)), wire(101, out(10, 0), tb(40, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100));
    }

    @Test
    void aTransitPoleConductsWhenTheDeviceIsOffAndANormalPoleDoesNot() {
        PanelContent c = on(List.of(device(10, 0, 1, false, false, true)),
                wire(100, source(1), in(10, 0)), wire(101, source(2), in(10, 1)),
                wire(102, out(10, 0), tb(40, 0, ContactSide.LEFT)), wire(103, out(10, 1), tb(41, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100, 101, 103));
    }

    @Test
    void anAtsPassesOnlyTheSelectedSourceWhenOnlySourceAIsWired() {
        for (AtsState state : AtsState.values()) {
            PanelContent c = on(List.of(ats(10, 0, 2, state, 1)), wire(100, source(1), in(10, 0)),
                    wire(102, out(10, 0), tb(40, 0, ContactSide.LEFT)));

            assertThat(energised(c).contains(id(102))).as(state.name()).isEqualTo(state == AtsState.A);
        }
    }

    @Test
    void anAtsPassesOnlyTheSelectedSourceWhenOnlySourceBIsWired() {
        for (AtsState state : AtsState.values()) {
            PanelContent c = on(List.of(ats(10, 0, 2, state, 1)), wire(101, source(2), in(10, 2)),
                    wire(102, out(10, 0), tb(40, 0, ContactSide.LEFT)));

            assertThat(energised(c).contains(id(102))).as(state.name()).isEqualTo(state == AtsState.B);
        }
    }

    @Test
    void anAtsInStateOffEnergisesNothingBehindIt() {
        PanelContent c = on(List.of(ats(10, 0, 2, AtsState.OFF, 1)), wire(100, source(1), in(10, 0)),
                wire(101, out(10, 0), tb(40, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100));
    }

    @Test
    void aBusbarConductsFromItsFeedToTheCoveredInputs() {
        PanelContent c = withWires(withRails(base(), rail(1, List.<Element>of(breaker(10, 0, 1, 1), breaker(11, 1, 1, 1)),
                List.of(busbar(60, BusbarType.L, 10, 2)))),
                wire(100, source(1), feed(60, 0)), wire(101, in(11, 0), tb(40, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100, 101));
    }

    @Test
    void aBusbarFeedThatIsNotWiredToASourceEnergisesNothing() {
        PanelContent c = withWires(withRails(base(), rail(1, List.<Element>of(breaker(10, 0, 1, 1), breaker(11, 1, 1, 1)),
                List.of(busbar(60, BusbarType.L, 10, 2)))), wire(101, in(11, 0), tb(40, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEmpty();
    }

    @Test
    void aTerminalBarJoinsAllItsContactsInTheTopAndTheBottomRow() {
        PanelContent c = withRows(withWires(base(), wire(100, source(1), tb(40, 0, ContactSide.TOP)),
                wire(101, tb(40, 1, ContactSide.BOTTOM), in(10, 0)), wire(102, source(2), tb(41, 0, ContactSide.TOP)),
                wire(103, tb(41, 1, ContactSide.BOTTOM), in(11, 0))), List.of(block(40, 0, 1, 2)),
                List.of(block(41, 0, 1, 2)));

        assertThat(energised(c)).isEqualTo(ids(100, 101, 102, 103));
    }

    @Test
    void aWireWhoseOnlyLiveEndIsItsEndIsEnergised() {
        PanelContent c = withWires(base(), wire(100, tb(40, 0, ContactSide.LEFT), source(1)));

        assertThat(energised(c)).isEqualTo(ids(100));
    }

    @Test
    void theResultCannotBeModified() {
        Set<String> result = energised(withWires(base(), wire(100, source(1), tb(40, 0, ContactSide.LEFT))));

        assertThatThrownBy(() -> result.add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> energised(base()).add("x")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void anL3BusbarEnergisesTheOutputsOfPolesTakingAFeedPhase() {
        // two 2-pole devices on L3: pole 0 takes a phase (L1, L2), the N pole is unjoined
        PanelContent c = withWires(withRails(base(), rail(1, List.<Element>of(breaker(10, 0, 1, 2), breaker(11, 1, 1, 2)),
                List.of(busbar(60, BusbarType.L3, 10, 2)))),
                wire(100, source(1), feed(60, 2)), wire(101, source(2), feed(60, 3)),
                wire(102, in(10, 0), tb(40, 0, ContactSide.LEFT)), wire(103, in(11, 0), tb(41, 0, ContactSide.LEFT)),
                wire(104, in(10, 1), tb(42, 0, ContactSide.LEFT)), wire(105, in(11, 1), tb(43, 0, ContactSide.LEFT)));

        // device 10 pole 0 <- L1 (feed 0, not wired), device 11 pole 0 <- L2 (feed 2, wired)
        assertThat(energised(c)).isEqualTo(ids(100, 101, 103));
    }

    @Test
    void anL3BusbarFeedPhaseEnergisesItsPoleAndTheUnjoinedNeutralStaysDead() {
        PanelContent c = withWires(withRails(base(), rail(1, List.<Element>of(breaker(10, 0, 1, 2)),
                List.of(busbar(60, BusbarType.L3, 10, 2)))),
                wire(100, source(1), feed(60, 0)), wire(101, in(10, 0), tb(40, 0, ContactSide.LEFT)),
                wire(102, in(10, 1), tb(41, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100, 101));
    }

    @Test
    void accessoryTerminalsJoinNothingSoAWireBehindALampIsNotEnergised() {
        PanelContent c = on(List.of(accessory(10, 0, 1, AccessoryType.LAMP, 1)),
                wire(100, source(1), in(10, 0)), wire(101, in(10, 1), tb(40, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100));
    }

    @Test
    void coilTerminalsJoinNothingNotEvenThePowerContacts() {
        PanelContent c = on(List.of(device(10, 0, 2, DeviceStyle.CONTACTOR, true, 1)),
                wire(100, source(1), coil(10, 0)), wire(101, coil(10, 1), tb(40, 0, ContactSide.LEFT)),
                wire(102, in(10, 0), tb(41, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEqualTo(ids(100));
    }

    @Test
    void aShortCircuitDoesNotChangeTheResult() {
        PanelContent c = withWires(base(), wire(100, source(1), source(2)), wire(101, source(3), tb(40, 0, ContactSide.LEFT)));

        assertThat(ShortCircuitChecker.check(c)).isNotEmpty();
        assertThat(energised(c)).isEqualTo(ids(100, 101));
    }

    @Test
    void aWireNotConnectedToAnySourceIsNotEnergised() {
        PanelContent c = withWires(base(), wire(100, tb(40, 0, ContactSide.LEFT), tb(41, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEmpty();
    }

    @Test
    void aPanelWithoutWiresHasNoEnergisedWires() {
        assertThat(energised(base())).isEmpty();
    }

    @Test
    void aPanelWithoutInputCableWiresEnergisesNothing() {
        PanelContent c = withWires(new PanelContent(60, base().inputCableSide(), base().outputCableSide(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of()), wire(100, tb(40, 0, ContactSide.LEFT),
                tb(41, 0, ContactSide.LEFT)));

        assertThat(energised(c)).isEmpty();
    }
}
