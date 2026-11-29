package app.electrical.core.geometry;

import static app.electrical.core.support.Panels.breaker;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Bend;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.support.Panels;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Terminal points: the pole x formula, coil / ATS / accessory slots, block contacts, busbar feeds, wire polylines. */
class TerminalsTest {

    private static PanelContent withRail(Rail rail) {
        return Panels.withRails(Panels.base(), rail);
    }

    private static Optional<Pt> point(Layout layout, Endpoint endpoint) {
        return Terminals.endpointPoint(layout, endpoint);
    }

    @Test
    void thePoleFormulaRoundsHalfUp() {
        // 1 module, 1 pole: floor((175 + 1) / 2) = 88; 2 modules, 2 poles: 88 and floor(1052 / 4) = 263
        assertThat(Geometry.terminalX(0, 1, 0, 1)).isEqualTo(88);
        assertThat(Geometry.terminalX(0, 2, 0, 2)).isEqualTo(88);
        assertThat(Geometry.terminalX(0, 2, 1, 2)).isEqualTo(263);
    }

    @Test
    void aSinglePoleBreakerMatchesThePrintFixture() {
        Layout layout = PanelLayout.compute(withRail(Panels.rail(1, breaker(1, 0, 1, 1))));

        // fixture: the wire ends at (288, 1900) on a breaker at x = 200 (print-schematic.svg, rail 1 at 1900..2800)
        // here the rail sits at railsTop 850 + 1500: y = 2350 - 450 = 1900
        assertThat(point(layout, Panels.in(1, 0))).contains(new Pt(288, 1900));
        assertThat(point(layout, Panels.out(1, 0))).contains(new Pt(288, 2800));
        assertThat(Terminals.endpointDirection(layout, Panels.in(1, 0))).contains(Direction.UP);
        assertThat(Terminals.endpointDirection(layout, Panels.out(1, 0))).contains(Direction.DOWN);
    }

    @Test
    void swappedSidesExchangeTheEdges() {
        Layout layout = PanelLayout.compute(withRail(Panels.rail(1, Panels.swapped(breaker(1, 0, 1, 1)))));

        assertThat(point(layout, Panels.in(1, 0))).contains(new Pt(288, 2800));
        assertThat(point(layout, Panels.out(1, 0))).contains(new Pt(288, 1900));
        assertThat(Terminals.endpointDirection(layout, Panels.in(1, 0))).contains(Direction.DOWN);
    }

    @Test
    void aCoilDeviceHasOneExtraSlotPerEdgeAndTheCoilTakesTheLast() {
        var contactor = Panels.device(1, 0, 1, DeviceStyle.CONTACTOR, true, 2);
        Layout layout = PanelLayout.compute(withRail(Panels.rail(1, contactor)));

        // n = 3 slots on 175 u: 29, 88, 146
        assertThat(point(layout, Panels.in(1, 0))).contains(new Pt(229, 1900));
        assertThat(point(layout, Panels.in(1, 1))).contains(new Pt(288, 1900));
        assertThat(point(layout, Panels.coil(1, 0))).contains(new Pt(346, 1900));
        assertThat(point(layout, Panels.coil(1, 1))).contains(new Pt(346, 2800));
        assertThat(point(layout, Panels.coil(1, 2))).isEmpty();
        // a device without a coil has no coil terminal
        Layout plain = PanelLayout.compute(withRail(Panels.rail(1, breaker(1, 0, 1, 1))));
        assertThat(point(plain, Panels.coil(1, 0))).isEmpty();
    }

    @Test
    void aThreePhaseAtsPlacesInputsAndOutputsByDrawingOrder() {
        Layout layout = PanelLayout.compute(withRail(Panels.rail(1, Panels.ats(1, 0, 4, AtsState.A, 3))));

        // inputs n = 8 on 700 u, drawing order [0, 4, 5, 1, 2, 6, 7, 3]: A L1 44, A L2 131, B L1 ... A N at slot 3
        assertThat(point(layout, Panels.in(1, 0))).contains(new Pt(244, 1900));
        assertThat(point(layout, Panels.in(1, 4))).contains(new Pt(331, 1900));
        assertThat(point(layout, Panels.in(1, 1))).contains(new Pt(506, 1900));
        // outputs n = 4 [0, 2, 3, 1]: the neutral takes the last slot = floor((700 * 7 + 4) / 8) = 613
        assertThat(point(layout, Panels.out(1, 1))).contains(new Pt(813, 2800));
        assertThat(point(layout, Panels.out(1, 4))).isEmpty();
    }

    @Test
    void aOnePhaseAtsHasFourInputsAndTwoOutputs() {
        Layout layout = PanelLayout.compute(withRail(Panels.rail(1, Panels.ats(1, 0, 2, AtsState.OFF, 1))));

        assertThat(point(layout, Panels.in(1, 3))).isPresent();
        assertThat(point(layout, Panels.in(1, 4))).isEmpty();
        assertThat(point(layout, Panels.out(1, 1))).isPresent();
        assertThat(point(layout, Panels.out(1, 2))).isEmpty();
    }

    @Test
    void accessoriesTakeSlotsInTableOrder() {
        Layout layout = PanelLayout.compute(withRail(Panels.rail(1,
                Panels.accessory(1, 0, 1, AccessoryType.LAMP, 3),
                Panels.accessory(2, 1, 3, AccessoryType.SOCKET, 0),
                Panels.accessory(3, 4, 2, AccessoryType.SPD, 1))));

        // 3-phase lamp on 1 module, n = 4: L1 22, L2 66, L3 109, N 153
        assertThat(point(layout, Panels.in(1, 3))).contains(new Pt(200 + 153, 1900));
        assertThat(point(layout, Panels.in(1, 1))).contains(new Pt(200 + 66, 1900));
        // a lamp has no output side
        assertThat(point(layout, Panels.out(1, 0))).isEmpty();
        // socket on 3 modules, inputs [L, N, PE] n = 3: PE = floor((525 * 5 + 3) / 6) = 438
        assertThat(point(layout, Panels.in(2, 4))).contains(new Pt(375 + 438, 1900));
        // 1-phase SPD on 2 modules: inputs L, N and PE on the output edge, n = 1: 175
        assertThat(point(layout, new Endpoint.PoleTerminal(id(3), 4, PoleSide.OUTPUT)))
                .contains(new Pt(900 + 175, 2800));
        assertThat(point(layout, new Endpoint.PoleTerminal(id(3), 4, PoleSide.INPUT))).isEmpty();
    }

    @Test
    void railBlockContactsSitOnTheLeftAndRightAtThe75uPitch() {
        Rail rail = Panels.rail(1, List.of(), List.of(Panels.block(7, 8, 1, 3)), List.of());
        Layout layout = PanelLayout.compute(withRail(rail));
        int boxX = 200 + 8 * 175;

        // contact k: y = boxY + 75 k + 38; left at x + 25, right at x + 175 - 25
        assertThat(point(layout, Panels.tb(7, 0, ContactSide.LEFT))).contains(new Pt(boxX + 25, 1938));
        assertThat(point(layout, Panels.tb(7, 2, ContactSide.RIGHT))).contains(new Pt(boxX + 150, 1900 + 150 + 38));
        assertThat(Terminals.endpointDirection(layout, Panels.tb(7, 0, ContactSide.LEFT))).contains(Direction.LEFT);
        // top / bottom does not exist on a rail block; neither does a fourth contact
        assertThat(point(layout, Panels.tb(7, 0, ContactSide.TOP))).isEmpty();
        assertThat(point(layout, Panels.tb(7, 3, ContactSide.LEFT))).isEmpty();
    }

    @Test
    void rowBlockContactsAreSpreadOverItsWidthAndWiredFromTopOrBottom() {
        PanelContent c = Panels.withRows(Panels.base(), List.of(Panels.block(7, 0, 2, 4)),
                List.of(Panels.block(8, 1, 1, 2)));
        Layout layout = PanelLayout.compute(c);

        // top row at y 450, 2 modules / 4 contacts: floor((350 * (2i + 1) + 4) / 8) = 44, 131, 219, 306
        assertThat(point(layout, Panels.tb(7, 0, ContactSide.TOP))).contains(new Pt(244, 450));
        assertThat(point(layout, Panels.tb(7, 3, ContactSide.BOTTOM))).contains(new Pt(200 + 306, 700));
        assertThat(Terminals.endpointDirection(layout, Panels.tb(7, 0, ContactSide.TOP))).contains(Direction.UP);
        assertThat(Terminals.endpointDirection(layout, Panels.tb(7, 0, ContactSide.BOTTOM)))
                .contains(Direction.DOWN);
        // the block of the bottom row lies in the bottom band
        BlockBox bottom = layout.blocks().get(id(8));
        assertThat(bottom.row()).contains(Row.BOTTOM);
        assertThat(bottom.y()).isEqualTo(layout.bottomRowY());
        assertThat(bottom.x()).isEqualTo(375);
        assertThat(point(layout, Panels.tb(7, 0, ContactSide.LEFT))).isEmpty();
    }

    @Test
    void busbarFeedsLieOnTheOuterEdgeAtTheDocumentedOffsets() {
        Rail rail = Panels.rail(1, List.of(breaker(1, 0, 3, 1), breaker(2, 3, 1, 1)),
                List.of(Panels.busbar(9, BusbarType.L3N, 1, 2)));
        Layout layout = PanelLayout.compute(withRail(rail));

        BusbarBox bar = layout.busbars().get(id(9));
        assertThat(bar).extracting(BusbarBox::x, BusbarBox::y, BusbarBox::w, BusbarBox::h)
                .containsExactly(200, 1840, 700, 60);
        // L3N: L1 30, L2 80, L3 130, N 180 from the anchor x; y = edge - 60; the wire leaves upwards
        assertThat(point(layout, Panels.feed(9, 0))).contains(new Pt(230, 1840));
        assertThat(point(layout, Panels.feed(9, 2))).contains(new Pt(280, 1840));
        assertThat(point(layout, Panels.feed(9, 3))).contains(new Pt(330, 1840));
        assertThat(point(layout, Panels.feed(9, 1))).contains(new Pt(380, 1840));
        assertThat(bar.feeds().keySet()).containsExactly(0, 2, 3, 1);
        assertThat(Terminals.endpointDirection(layout, Panels.feed(9, 0))).contains(Direction.UP);
    }

    @Test
    void anLNBusbarHasTwoFeedsAndAnLBusbarOne() {
        Rail rail = Panels.rail(1, List.of(breaker(1, 0, 1, 1), breaker(2, 1, 1, 1), breaker(3, 2, 1, 1)),
                List.of(Panels.busbar(8, BusbarType.LN, 1, 2), Panels.busbar(9, BusbarType.L, 3, 2)));
        Layout layout = PanelLayout.compute(withRail(rail));

        assertThat(point(layout, Panels.feed(8, 0))).contains(new Pt(230, 1840));
        assertThat(point(layout, Panels.feed(8, 1))).contains(new Pt(290, 1840));
        assertThat(point(layout, Panels.feed(8, 2))).isEmpty();
        // the L busbar anchored at the third device: its second item does not exist, the bar covers what the rail has
        assertThat(point(layout, Panels.feed(9, 0))).contains(new Pt(200 + 350 + 30, 1840));
        assertThat(layout.busbars().get(id(9)).coveredCount()).isEqualTo(1);
        assertThat(layout.busbars().get(id(9)).w()).isEqualTo(175);
    }

    @Test
    void aSwappedBusbarSitsAgainstTheBottomEdgeAndItsFeedsLeaveDownwards() {
        Rail rail = Panels.rail(1, List.of(Panels.swapped(breaker(1, 0, 1, 1)), Panels.swapped(breaker(2, 1, 1, 1))),
                List.of(Panels.busbar(9, BusbarType.L, 1, 2)));
        Layout layout = PanelLayout.compute(withRail(rail));

        BusbarBox bar = layout.busbars().get(id(9));
        assertThat(bar.y()).isEqualTo(2800);
        assertThat(point(layout, Panels.feed(9, 0))).contains(new Pt(230, 2860));
        assertThat(Terminals.endpointDirection(layout, Panels.feed(9, 0))).contains(Direction.DOWN);
    }

    @Test
    void threePhaseBusbarLabelsFollowThePerDevicePhaseCounter() {
        // 1-pole, 2-pole and 4-pole breakers on an L3 busbar: [L1] [L2, -] [L3, L1, L2, -]
        Rail rail = Panels.rail(1, List.of(breaker(1, 0, 1, 1), breaker(2, 1, 1, 2), breaker(3, 2, 1, 4)),
                List.of(Panels.busbar(9, BusbarType.L3, 1, 3)));
        Layout layout = PanelLayout.compute(withRail(rail));

        assertThat(layout.busbars().get(id(9)).poleLabels()).extracting(BusbarBox.PoleLabel::text)
                .containsExactly("L1", "L2", "–", "L3", "L1", "L2", "–");
        // L3N: the N poles are joined to feed 1
        Rail withN = Panels.rail(1, List.of(breaker(1, 0, 1, 1), breaker(2, 1, 1, 2), breaker(3, 2, 1, 4)),
                List.of(Panels.busbar(9, BusbarType.L3N, 1, 3)));
        assertThat(PanelLayout.compute(withRail(withN)).busbars().get(id(9)).poleLabels())
                .extracting(BusbarBox.PoleLabel::text).containsExactly("L1", "L2", "N", "L3", "L1", "L2", "N");
        // the label x is the pole input x of the device: breaker 2 (2 poles, 1 module): 200 + 175 + 44
        assertThat(layout.busbars().get(id(9)).poleLabels().get(1).x()).isEqualTo(375 + 44);
        // L / LN busbars have no labels
        Rail plain = Panels.rail(1, List.of(breaker(1, 0, 1, 1), breaker(2, 1, 1, 1)),
                List.of(Panels.busbar(9, BusbarType.LN, 1, 2)));
        assertThat(PanelLayout.compute(withRail(plain)).busbars().get(id(9)).poleLabels()).isEmpty();
    }

    @Test
    void aBusbarWithAMissingAnchorIsNotDrawn() {
        Rail rail = Panels.rail(1, List.of(breaker(1, 0, 1, 1)), List.of(Panels.busbar(9, BusbarType.L, 55, 2)));

        assertThat(PanelLayout.compute(withRail(rail)).busbars()).isEmpty();
    }

    @Test
    void aWireIsThePolylineStartBendsEnd() {
        Rail rail = Panels.rail(1, breaker(1, 0, 1, 1));
        PanelContent c = Panels.withWires(withRail(rail), Panels.wire(50, Panels.source(1), Panels.in(1, 0),
                List.of(new Bend(100, 1100), new Bend(288, 1100))));
        Layout layout = PanelLayout.compute(c);

        assertThat(Terminals.wirePolyline(layout, c.wires().get(0))).contains(
                List.of(new Pt(100, 300), new Pt(100, 1100), new Pt(288, 1100), new Pt(288, 1900)));
    }

    @Test
    void aWireWithAnUnknownEndpointHasNoPolyline() {
        PanelContent c = Panels.withWires(Panels.base(), Panels.wire(50, Panels.source(1), Panels.in(99, 0)));

        assertThat(Terminals.wirePolyline(PanelLayout.compute(c), c.wires().get(0))).isEmpty();
    }

    @Test
    void theViewBoundsGrowToIncludeBendsOutsideTheSheet() {
        PanelContent c = Panels.withWires(Panels.base(), Panels.wire(50, Panels.source(1), Panels.source(2),
                List.of(new Bend(-300, 200), new Bend(11500, 5000))));
        Layout layout = PanelLayout.compute(c);

        Terminals.Bounds bounds = Terminals.viewBounds(layout, c.wires());

        assertThat(bounds).isEqualTo(new Terminals.Bounds(-300, 0, 11500 + 300, 5000));
        assertThat(Terminals.viewBounds(layout, List.of()))
                .isEqualTo(new Terminals.Bounds(0, 0, layout.width(), layout.height()));
    }
}
