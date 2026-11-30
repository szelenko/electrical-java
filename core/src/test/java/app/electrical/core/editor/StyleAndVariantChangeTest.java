package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.accessory;
import static app.electrical.core.editor.EditorFixtures.ats;
import static app.electrical.core.editor.EditorFixtures.block;
import static app.electrical.core.editor.EditorFixtures.busbar;
import static app.electrical.core.editor.EditorFixtures.coil;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.device;
import static app.electrical.core.editor.EditorFixtures.elementOf;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.out;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.runResult;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.wire;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.withAuto;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.withWires;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.PoleSide;
import app.electrical.core.model.Wire;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Style, ATS phases and accessory phases changes and the wires they delete (port of accessories/threePhase specs). */
class StyleAndVariantChangeTest {

    private static ElementPatch patch() {
        return ElementPatch.none();
    }

    private static final int E = 20;

    /** A 2-module, 2-pole contactor with wires on A1, A2 and pole 0 input. */
    private static PanelContent withCoilWires() {
        PanelContent c = withRails(content(), rail(10, 150, device(E, 0, 2, DeviceStyle.CONTACTOR, 2)));
        return withWires(Edit.withInputCables(c, List.of(inputCable(1, 2, 3))), List.of(
                wire(30, cw(2), coil(E, 0)), wire(31, cw(3), coil(E, 1)), wire(32, cw(2), in(E, 0))));
    }

    // ---- creating coil devices and accessories ----

    @ParameterizedTest
    @EnumSource(DeviceStyle.class)
    void aNewDeviceOfEveryStyleIsAcceptedOnAnEmptyRailAndValid(DeviceStyle style) {
        PanelContent c = withRails(content(), rail(10, 150));
        PanelContent out = run(c, ElementCommands.addElement(id(10),
                Creation.newDevice(style, id(E), 0, Phases.ONE)));
        assertThat(((Device) elementOf(out, E)).style()).isEqualTo(style);
        assertThat(((Device) elementOf(out, E)).on()).isTrue();
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(AccessoryType.class)
    void aNewAccessoryOfEveryTypeIsAcceptedAndValid(AccessoryType type) {
        PanelContent c = withRails(content(), rail(10, 150));
        PanelContent out = run(c, ElementCommands.addElement(id(10), Creation.newAccessory(type, id(E), 0, Phases.ONE)));
        assertThat(elementOf(out, E)).isInstanceOf(Accessory.class);
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void aCoilDeviceWithFourPolesOnOneModuleIsRejectedButThreeAreAccepted() {
        PanelContent c = withRails(content(), rail(10, 150));
        assertThat(rejection(c, ElementCommands.addElement(id(10), device(E, 0, 1, DeviceStyle.CONTACTOR, 4))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_COIL);
        assertThat(ElementCommands.addElement(id(10), device(E, 0, 1, DeviceStyle.CONTACTOR, 3)).apply(c).ok())
                .isTrue();
    }

    @Test
    void aSocketWithPhasesOrALampWithoutPhasesIsRejectedOnAdd() {
        PanelContent c = withRails(content(), rail(10, 150));
        assertThat(rejection(c, ElementCommands.addElement(id(10), accessory(E, 0, AccessoryType.SOCKET, 1, 3))))
                .isEqualTo(Rejection.INVALID);
        assertThat(rejection(c, ElementCommands.addElement(id(10), accessory(E, 0, AccessoryType.LAMP, 0, 1))))
                .isEqualTo(Rejection.INVALID);
        assertThat(ElementCommands.addElement(id(10), accessory(E, 0, AccessoryType.SOCKET, 0, 3)).apply(c).ok())
                .isTrue();
    }

    // ---- style change cascades ----

    @Test
    void contactorToBreakerDropsTheCoilWiresAndKeepsThePoleWire() {
        PanelContent c = withCoilWires();
        CommandResult.Applied res = runResult(c, ElementCommands.updateElement(id(E),
                patch().withStyle(DeviceStyle.BREAKER)));
        assertThat(res.removedWires()).isEqualTo(2);
        assertThat(wireIds(res.content())).containsExactly(id(32));
        assertThat(((Device) elementOf(res.content(), E)).style()).isEqualTo(DeviceStyle.BREAKER);
        assertThat(elementOf(res.content(), E).widthModules()).isEqualTo(2);
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
        assertThat(c.wires()).hasSize(3); // the input content is untouched
    }

    @ParameterizedTest
    @EnumSource(value = DeviceStyle.class, names = {"RCBO", "SWITCH", "RCD", "VOLTAGE_RELAY"})
    void contactorToAnyNonCoilStyleDropsTheCoilWires(DeviceStyle style) {
        CommandResult.Applied res = runResult(withCoilWires(),
                ElementCommands.updateElement(id(E), patch().withStyle(style)));
        assertThat(res.removedWires()).isEqualTo(2);
    }

    @Test
    void contactorAndImpulseRelayKeepTheCoilWiresBothWays() {
        CommandResult.Applied res = runResult(withCoilWires(),
                ElementCommands.updateElement(id(E), patch().withStyle(DeviceStyle.IMPULSE_RELAY)));
        assertThat(res.removedWires()).isZero();
        assertThat(wireIds(res.content())).containsExactly(id(30), id(31), id(32));
        CommandResult.Applied back = runResult(res.content(),
                ElementCommands.updateElement(id(E), patch().withStyle(DeviceStyle.CONTACTOR)));
        assertThat(back.removedWires()).isZero();
    }

    @Test
    void breakerToContactorDeletesNothing() {
        PanelContent c = withWires(withRails(content(), rail(10, 150, dev(E, 0, 2, 2))),
                List.of(wire(30, cw(2), out(E, 1))));
        CommandResult.Applied res = runResult(c, ElementCommands.updateElement(id(E),
                patch().withStyle(DeviceStyle.CONTACTOR)));
        assertThat(res.removedWires()).isZero();
        assertThat(wireIds(res.content())).containsExactly(id(30));
    }

    @Test
    void aFourPoleBreakerOnOneModuleCannotBecomeACoilDevice() {
        PanelContent c = withRails(content(), rail(10, 150, dev(E, 0, 1, 4)));
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withStyle(DeviceStyle.CONTACTOR))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_COIL);
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withStyle(DeviceStyle.IMPULSE_RELAY))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_COIL);
    }

    @Test
    void threePolesOnOneModuleMayBecomeAContactor() {
        PanelContent c = withRails(content(), rail(10, 150, dev(E, 0, 1, 3)));
        assertThat(ElementCommands.updateElement(id(E), patch().withStyle(DeviceStyle.CONTACTOR)).apply(c).ok())
                .isTrue();
    }

    @Test
    void aDeviceCoveredByABusbarCannotBecomeACoilDevice() {
        PanelContent c = withRails(content(), rail(10, 150, List.of(dev(E, 0, 1, 2), dev(21, 1, 1, 2)),
                List.of(busbar(60, BusbarType.L, E, 2))));
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withStyle(DeviceStyle.CONTACTOR))))
                .isEqualTo(Rejection.COIL_UNDER_BUSBAR);
        assertThat(rejection(c, ElementCommands.updateElement(id(21), patch().withStyle(DeviceStyle.IMPULSE_RELAY))))
                .isEqualTo(Rejection.COIL_UNDER_BUSBAR);
        assertThat(ElementCommands.updateElement(id(21), patch().withStyle(DeviceStyle.RCBO)).apply(c).ok()).isTrue();
    }

    @Test
    void aPoleCountIncreaseThatBreaksTheCoilDensityIsRejected() {
        PanelContent c = withRails(content(), rail(10, 150, device(E, 0, 1, DeviceStyle.CONTACTOR, 3)));
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withPoleCount(4))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_COIL);
    }

    @Test
    void narrowingACoilDeviceBelowItsDensityIsRejected() {
        PanelContent c = withRails(content(), rail(10, 150, device(E, 0, 2, DeviceStyle.CONTACTOR, 5)));
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withWidth(1))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_COIL);
    }

    @Test
    void reducingThePolesOfAContactorDropsTheRemovedPoleWiresButKeepsTheCoilWires() {
        // pole 0 kept: the wires on A1, A2 and pole 0 survive
        assertThat(runResult(withCoilWires(), ElementCommands.updateElement(id(E), patch().withPoleCount(1)))
                .removedWires()).isZero();
        PanelContent c = withWires(withRails(Edit.withInputCables(content(), List.of(inputCable(1, 2, 3))),
                rail(10, 150, device(E, 0, 2, DeviceStyle.CONTACTOR, 2))),
                List.of(wire(30, cw(2), coil(E, 0)), wire(31, cw(3), in(E, 1))));
        CommandResult.Applied reduced = runResult(c, ElementCommands.updateElement(id(E), patch().withPoleCount(1)));
        assertThat(reduced.removedWires()).isEqualTo(1);
        assertThat(wireIds(reduced.content())).containsExactly(id(30));
    }

    @Test
    void deletingAContactorRemovesItsCoilWiresToo() {
        assertThat(runResult(withCoilWires(), ElementCommands.removeElement(id(E))).removedWires()).isEqualTo(3);
    }

    @Test
    void togglingAContactorSwitchesItLikeAnyDevice() {
        PanelContent out = run(withCoilWires(), ElementCommands.toggleElement(id(E)));
        assertThat(((Device) elementOf(out, E)).on()).isFalse();
    }

    // ---- ATS phases ----

    /** An ATS (4 modules) with a wire on every input (to a cable wire) and every output (to a rail block). */
    private static PanelContent atsWorld(int phases) {
        int inputs = phases == 3 ? 8 : 4;
        int outputs = phases == 3 ? 4 : 2;
        PanelContent c = new PanelContent(40, app.electrical.core.model.CableSide.TOP,
                app.electrical.core.model.CableSide.BOTTOM,
                List.of(inputCable(1, 2, 3, 4, 5), inputCable(6, 7, 8, 9, 10)), List.of(), List.of(), List.of(),
                List.of(rail(80, 150, List.of(ats(20, 0, 4, phases)), List.of(block(40, 6, 4)), List.of())),
                List.of());
        for (int i = 0; i < inputs; i++) {
            c = withAuto(c, 30 + i, cw(2 + i + (i > 3 ? 1 : 0)), in(20, i));
        }
        for (int o = 0; o < outputs; o++) {
            c = withAuto(c, 50 + o, out(20, o), term(40, o));
        }
        return c;
    }

    @Test
    void atsThreeToOneDeletesInputs4To7AndOutputs2To3AsOneCommandAndCountsThem() {
        PanelContent before = atsWorld(3);
        assertThat(before.wires()).hasSize(12);
        CommandResult.Applied res = runResult(before, ElementCommands.updateElement(id(20),
                patch().withPhases(Phases.ONE)));
        assertThat(res.removedWires()).isEqualTo(6);
        assertThat(wireIds(res.content())).containsExactlyInAnyOrder(id(30), id(31), id(32), id(33), id(50), id(51));
        Ats el = (Ats) elementOf(res.content(), 20);
        assertThat(el.phases()).isEqualTo(Phases.ONE);
        assertThat(el.widthModules()).isEqualTo(4);
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
        assertThat(before.wires()).hasSize(12); // undo restores the previous content
    }

    @Test
    void atsOneToThreeDeletesNothingAndKeepsTheWidth() {
        PanelContent before = atsWorld(1);
        CommandResult.Applied res = runResult(before, ElementCommands.updateElement(id(20),
                patch().withPhases(Phases.THREE)));
        assertThat(res.removedWires()).isZero();
        assertThat(res.content().wires()).hasSameSizeAs(before.wires());
        assertThat(((Ats) elementOf(res.content(), 20)).widthModules()).isEqualTo(4);
    }

    @Test
    void atsOneToThreeOnATwoModuleAtsKeepsTheWidth() {
        PanelContent c = withRails(content(), rail(10, 150, ats(20, 0, 2, 1)));
        PanelContent out = run(c, ElementCommands.updateElement(id(20), patch().withPhases(Phases.THREE)));
        assertThat(((Ats) elementOf(out, 20)).widthModules()).isEqualTo(2);
        assertThat(((Ats) elementOf(out, 20)).phases()).isEqualTo(Phases.THREE);
    }

    @Test
    void atsSamePhasesIsANoOpReturningTheSameContent() {
        PanelContent c = atsWorld(3);
        assertThat(run(c, ElementCommands.updateElement(id(20), patch().withPhases(Phases.THREE)))).isSameAs(c);
    }

    @Test
    void atsWiresOnTheSharedFirstFourInputsAndTwoOutputsSurviveThreeToOne() {
        PanelContent out = run(atsWorld(3), ElementCommands.updateElement(id(20), patch().withPhases(Phases.ONE)));
        for (Wire w : out.wires()) {
            for (var e : List.of(w.start(), w.end())) {
                if (e instanceof app.electrical.core.model.Endpoint.PoleTerminal p) {
                    assertThat(p.poleIndex()).isLessThanOrEqualTo(p.side() == PoleSide.INPUT ? 3 : 1);
                }
            }
        }
    }

    @Test
    void phasesOnADeviceIsRejected() {
        PanelContent c = withRails(content(), rail(10, 150, dev(20, 0, 1, 1)));
        assertThat(rejection(c, ElementCommands.updateElement(id(20), patch().withPhases(Phases.THREE))))
                .isEqualTo(Rejection.INVALID);
    }

    @Test
    void addElementAcceptsAThreePhaseAts() {
        PanelContent c = withRails(content(), rail(10, 150));
        PanelContent out = run(c, ElementCommands.addElement(id(10), ats(20, 0, 4, 3)));
        assertThat(((Ats) elementOf(out, 20)).phases()).isEqualTo(Phases.THREE);
    }

    // ---- accessory phases ----

    private static PanelContent lamp(int phases) {
        PanelContent c = Edit.withInputCables(content(), List.of(inputCable(1, 2, 3, 4, 5)));
        return withWires(withRails(c, rail(10, 150, accessory(E, 0, AccessoryType.LAMP, phases, 1))), List.of(
                wire(30, cw(2), in(E, 0)), wire(31, cw(3), in(E, 1)), wire(32, cw(4), in(E, 2)),
                wire(33, cw(5), in(E, 3))));
    }

    @Test
    void lampThreeToOneDropsTheL2AndL3WiresKeepsLAndNAndTheWidth() {
        CommandResult.Applied res = runResult(lamp(3), ElementCommands.updateElement(id(E),
                patch().withPhases(Phases.ONE)));
        assertThat(res.removedWires()).isEqualTo(2);
        assertThat(wireIds(res.content())).containsExactly(id(30), id(33));
        Accessory a = (Accessory) elementOf(res.content(), E);
        assertThat(a.phases()).isEqualTo(AccessoryPhases.ONE);
        assertThat(a.widthModules()).isEqualTo(1);
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void lampOneToThreeDeletesNothing() {
        PanelContent c = withWires(withRails(Edit.withInputCables(content(), List.of(inputCable(1, 2))),
                rail(10, 150, accessory(E, 0, AccessoryType.LAMP, 1, 1))), List.of(wire(30, cw(2), in(E, 3))));
        CommandResult.Applied res = runResult(c, ElementCommands.updateElement(id(E), patch().withPhases(Phases.THREE)));
        assertThat(res.removedWires()).isZero();
        assertThat(((Accessory) elementOf(res.content(), E)).phases()).isEqualTo(AccessoryPhases.THREE);
    }

    @Test
    void aThreePhaseSpdOnTwoModulesStaysTwoModulesAndKeepsItsPeWireWhenGoingToOnePhase() {
        PanelContent c = withWires(withRails(Edit.withInputCables(content(), List.of(inputCable(1, 2, 3))),
                rail(10, 150, accessory(E, 0, AccessoryType.SPD, 3, 2))),
                List.of(wire(30, cw(2), out(E, 4)), wire(31, cw(3), in(E, 2))));
        CommandResult.Applied res = runResult(c, ElementCommands.updateElement(id(E), patch().withPhases(Phases.ONE)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(wireIds(res.content())).containsExactly(id(30));
        assertThat(elementOf(res.content(), E).widthModules()).isEqualTo(2);
    }

    @Test
    void aSocketHasNoPhasesToChange() {
        PanelContent c = withRails(content(), rail(10, 150, accessory(E, 0, AccessoryType.SOCKET, 0, 3)));
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withPhases(Phases.ONE))))
                .isEqualTo(Rejection.INVALID);
    }

    @Test
    void deviceOnlyFieldsOnAnAccessoryAreRejected() {
        PanelContent c = lamp(3);
        for (ElementPatch bad : List.of(patch().withOn(false), patch().withStyle(DeviceStyle.BREAKER),
                patch().withPoleCount(2), patch().withState(app.electrical.core.model.AtsState.A))) {
            assertThat(rejection(c, ElementCommands.updateElement(id(E), bad))).isEqualTo(Rejection.INVALID);
        }
    }

    @Test
    void anAccessoryChangesLabelMarkingWidthAndSidesAndKeepsItsWires() {
        CommandResult.Applied res = runResult(lamp(3), ElementCommands.updateElement(id(E),
                patch().withLabel("HL1").withMarking("H1").withWidth(2).withSidesSwapped(true)));
        Accessory a = (Accessory) elementOf(res.content(), E);
        assertThat(a.label()).isEqualTo("HL1");
        assertThat(a.marking()).isEqualTo("H1");
        assertThat(a.widthModules()).isEqualTo(2);
        assertThat(a.sidesSwapped()).isTrue();
        assertThat(res.removedWires()).isZero();
    }

    @Test
    void anAccessoryWidthThatOverlapsTheNeighbourIsRejected() {
        PanelContent c = withRails(content(), rail(10, 150, accessory(E, 0, AccessoryType.LAMP, 1, 1), dev(21, 1, 1, 1)));
        assertThat(rejection(c, ElementCommands.updateElement(id(E), patch().withWidth(2)))).isEqualTo(Rejection.OVERLAP);
    }

    @Test
    void copyingAnAccessoryKeepsTypePhasesAndSettingsWithoutWires() {
        Accessory spd = new Accessory(id(E), 0, 4, "SPD", "F1", false, AccessoryType.SPD, AccessoryPhases.THREE);
        PanelContent c = withWires(withRails(content(), rail(10, 150, spd)), List.of(wire(30, cw(2), in(E, 0))));
        PanelContent out = run(c, ElementCommands.copyItem(id(E), id(70), new ElementCommands.CopyTarget.OnRail(id(10)), 6));
        assertThat(elementOf(out, 70)).isEqualTo(new Accessory(id(70), 6, 4, "SPD", "F1", false, AccessoryType.SPD,
                AccessoryPhases.THREE));
        assertThat(out.wires()).hasSize(1);
        assertThat(rejection(c, ElementCommands.copyItem(id(E), id(70), new ElementCommands.CopyTarget.OnRail(id(10)), 2)))
                .isEqualTo(Rejection.OVERLAP);
    }

    @Test
    void deletingAnAccessoryRemovesItsWiresAndLeavesTheInputContentIntact() {
        PanelContent c = lamp(3);
        CommandResult.Applied res = runResult(c, ElementCommands.removeElement(id(E)));
        assertThat(res.removedWires()).isEqualTo(4);
        assertThat(res.content().rails().get(0).elements()).isEmpty();
        assertThat(c.wires()).hasSize(4);
    }

    @Test
    void anAccessoryAndAnAtsCannotAnchorABusbar() {
        PanelContent c = withRails(content(), rail(10, 150, accessory(E, 0, AccessoryType.LAMP, 1, 1), dev(21, 1, 1, 1)));
        assertThat(rejection(c, BusbarCommands.addBusbar(id(60), BusbarType.L, id(E)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
        PanelContent ats = withRails(content(), rail(10, 150, ats(E, 0, 2, 1), dev(21, 2, 1, 1)));
        assertThat(rejection(ats, BusbarCommands.addBusbar(id(60), BusbarType.L, id(E)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
    }

    @Test
    void aBusbarDoesNotReachOverAnAccessoryInTheWay() {
        PanelContent c = withRails(content(), rail(10, 150, dev(20, 0, 1, 1), accessory(21, 1, AccessoryType.LAMP, 1, 1),
                dev(22, 2, 1, 1)));
        assertThat(rejection(c, BusbarCommands.addBusbar(id(60), BusbarType.L, id(20)))).isEqualTo(Rejection.BUSBAR_NO_ROOM);
    }

    @Test
    void phasesPatchOnAnAtsOnlyChangesTheRequestedFields() {
        PanelContent c = withRails(content(), rail(10, 150, ats(E, 0, 4, 1)));
        PanelContent out = run(c, ElementCommands.updateElement(id(E), patch().withLabel("A").withSidesSwapped(true)));
        Ats a = (Ats) elementOf(out, E);
        assertThat(a.label()).isEqualTo("A");
        assertThat(a.sidesSwapped()).isTrue();
        assertThat(a.phases()).isEqualTo(Phases.ONE);
    }
}
