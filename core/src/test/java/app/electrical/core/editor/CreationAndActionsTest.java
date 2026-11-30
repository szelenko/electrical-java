package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.block;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejected;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.rowBlock;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.withRows;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Accessory;
import app.electrical.core.model.AccessoryPhases;
import app.electrical.core.model.AccessoryType;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.Device;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import app.electrical.core.model.Pole;
import app.electrical.core.model.Rail;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Creation defaults (1-phase and 3-phase dialog modes) and the toolbar / dialog actions that plan commands. */
class CreationAndActionsTest {

    /** Sequential ids: 1000, 1001, ... */
    private static IdSupplier sequence() {
        AtomicInteger n = new AtomicInteger(1000);
        return () -> id(n.getAndIncrement());
    }

    // ---- device defaults ----

    static Stream<Arguments> defaults() {
        return Stream.of(
                Arguments.of(DeviceStyle.BREAKER, Phases.ONE, 1, List.of(false)),
                Arguments.of(DeviceStyle.RCD, Phases.ONE, 2, List.of(false, false)),
                Arguments.of(DeviceStyle.VOLTAGE_RELAY, Phases.ONE, 2, List.of(false, true)),
                Arguments.of(DeviceStyle.RCBO, Phases.ONE, 2, List.of(false, false)),
                Arguments.of(DeviceStyle.SWITCH, Phases.ONE, 2, List.of(false, false)),
                Arguments.of(DeviceStyle.CONTACTOR, Phases.ONE, 1, List.of(false, false)),
                Arguments.of(DeviceStyle.IMPULSE_RELAY, Phases.ONE, 1, List.of(false)),
                Arguments.of(DeviceStyle.BREAKER, Phases.THREE, 3, List.of(false, false, false)),
                Arguments.of(DeviceStyle.RCD, Phases.THREE, 4, List.of(false, false, false, false)),
                Arguments.of(DeviceStyle.RCBO, Phases.THREE, 4, List.of(false, false, false, false)),
                Arguments.of(DeviceStyle.SWITCH, Phases.THREE, 4, List.of(false, false, false, false)),
                Arguments.of(DeviceStyle.VOLTAGE_RELAY, Phases.THREE, 4, List.of(false, false, false, true)),
                Arguments.of(DeviceStyle.CONTACTOR, Phases.THREE, 2, List.of(false, false, false, false)),
                Arguments.of(DeviceStyle.IMPULSE_RELAY, Phases.THREE, 1, List.of(false)));
    }

    @ParameterizedTest(name = "{0} in {1} mode")
    @MethodSource("defaults")
    void deviceDefaultsFollowTheStyleAndTheMode(DeviceStyle style, Phases mode, int width, List<Boolean> transit) {
        Creation.DeviceDefaults d = Creation.deviceDefaults(style, mode);
        assertThat(d.widthModules()).isEqualTo(width);
        assertThat(d.transit()).isEqualTo(transit);
    }

    @ParameterizedTest(name = "{0} in {1} mode")
    @MethodSource("defaults")
    void aNewDeviceIsSwitchedOnWithTheDefaultsAndPassesTheRailRules(DeviceStyle style, Phases mode, int width,
            List<Boolean> transit) {
        Device d = Creation.newDevice(style, id(20), 2, mode);
        assertThat(d.on()).isTrue();
        assertThat(d.label()).isEmpty();
        assertThat(d.marking()).isEmpty();
        assertThat(d.sidesSwapped()).isFalse();
        assertThat(d.offsetModules()).isEqualTo(2);
        assertThat(d.widthModules()).isEqualTo(width);
        assertThat(d.poles()).extracting(Pole::transit).isEqualTo(transit);
        PanelContent c = withRails(content(), rail(10, 150));
        PanelContent out = run(c, ElementCommands.addElement(id(10), d));
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void changingTheStyleLaterKeepsWidthAndPolesBecauseDefaultsApplyOnlyAtCreation() {
        PanelContent c = withRails(content(), rail(10, 150, Creation.newDevice(DeviceStyle.RCD, id(20), 0, Phases.ONE)));
        PanelContent out = run(c, ElementCommands.updateElement(id(20), ElementPatch.none().withStyle(DeviceStyle.BREAKER)));
        Device d = (Device) out.rails().get(0).elements().get(0);
        assertThat(d.widthModules()).isEqualTo(2);
        assertThat(d.poles()).hasSize(2);
    }

    // ---- ATS, accessories, blocks ----

    @Test
    void anAtsStartsInStateAWithTwoOrFourModules() {
        assertThat(Creation.atsDefaultWidth(Phases.ONE)).isEqualTo(2);
        assertThat(Creation.atsDefaultWidth(Phases.THREE)).isEqualTo(4);
        Ats one = Creation.newAts(id(20), 0, Phases.ONE);
        assertThat(one).isEqualTo(new Ats(id(20), 0, 2, "", "", false, AtsState.A, Phases.ONE));
        assertThat(Creation.newAts(id(20), 0, Phases.THREE)).isEqualTo(new Ats(id(20), 0, 4, "", "", false,
                AtsState.A, Phases.THREE));
    }

    static Stream<Arguments> accessories() {
        return Stream.of(
                Arguments.of(AccessoryType.SPD, Phases.ONE, AccessoryPhases.ONE, 2),
                Arguments.of(AccessoryType.SPD, Phases.THREE, AccessoryPhases.THREE, 4),
                Arguments.of(AccessoryType.SOCKET, Phases.ONE, AccessoryPhases.NONE, 3),
                Arguments.of(AccessoryType.SOCKET, Phases.THREE, AccessoryPhases.NONE, 3),
                Arguments.of(AccessoryType.LAMP, Phases.ONE, AccessoryPhases.ONE, 1),
                Arguments.of(AccessoryType.LAMP, Phases.THREE, AccessoryPhases.THREE, 1));
    }

    @ParameterizedTest(name = "{0} in {1} mode")
    @MethodSource("accessories")
    void newAccessoriesTakeTheirPhasesAndWidthFromTheTypeAndTheMode(AccessoryType type, Phases mode,
            AccessoryPhases phases, int width) {
        assertThat(Creation.accessoryPhases(type, mode)).isEqualTo(phases);
        assertThat(Creation.accessoryDefaultWidth(type, phases)).isEqualTo(width);
        Accessory a = Creation.newAccessory(type, id(20), 1, mode);
        assertThat(a).isEqualTo(new Accessory(id(20), 1, width, "", "", false, type, phases));
    }

    @Test
    void newBlocksAreOneModuleWithTwoGreyContactsOnARailAndInARow() {
        assertThat(Creation.newRailBlock(id(40), 3)).isEqualTo(new TerminalBlock(id(40), 3, 1, 2, ItemColour.DEFAULT, ""));
        assertThat(Creation.newRowBlock(id(40), 3)).isEqualTo(new TerminalBlock(id(40), 3, 1, 2, ItemColour.DEFAULT, ""));
        assertThat(Creation.NEW_BLOCK_TERMINALS).isEqualTo(2);
        assertThat(Creation.NEW_BLOCK_WIDTH).isEqualTo(1);
    }

    @Test
    void theBusbarCardsFollowThePhaseMode() {
        assertThat(Creation.busbarType(Phases.ONE, false)).isEqualTo(BusbarType.L);
        assertThat(Creation.busbarType(Phases.ONE, true)).isEqualTo(BusbarType.LN);
        assertThat(Creation.busbarType(Phases.THREE, false)).isEqualTo(BusbarType.L3);
        assertThat(Creation.busbarType(Phases.THREE, true)).isEqualTo(BusbarType.L3N);
    }

    // ---- Actions.targetRail ----

    private static PanelContent twoRails() {
        return withRails(content(), rail(10, 150, dev(20, 0, 1, 1)), rail(11, 100, List.of(dev(21, 0, 1, 1), dev(22, 1, 1, 1)),
                List.of(block(40, 5, 2)), List.of(EditorFixtures.busbar(60, BusbarType.L, 21, 2))));
    }

    @Test
    void targetRailIsTheFirstRailWithoutASelection() {
        assertThat(Actions.targetRail(twoRails(), Optional.empty())).map(Rail::id).contains(id(10));
    }

    @Test
    void targetRailIsTheRailOfTheSelectedRailElementBusbarOrRailBlock() {
        PanelContent c = twoRails();
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.RAIL, id(11))))).map(Rail::id).contains(id(11));
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.ELEMENT, id(21))))).map(Rail::id).contains(id(11));
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.BUSBAR, id(60))))).map(Rail::id).contains(id(11));
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.BLOCK, id(40))))).map(Rail::id).contains(id(11));
    }

    @Test
    void targetRailFallsBackToTheFirstRailForARowBlockACableOrAnUnknownSelection() {
        PanelContent c = withRows(twoRails(), List.of(rowBlock(50, 0, 2)), List.of());
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.BLOCK, id(50))))).map(Rail::id).contains(id(10));
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.INPUT_CABLE, id(1))))).map(Rail::id).contains(id(10));
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.ELEMENT, id(99))))).isEmpty();
        assertThat(Actions.targetRail(c, Optional.of(new ItemRef(ItemRef.Kind.RAIL, id(99))))).isEmpty();
    }

    @Test
    void targetRailIsEmptyWhenThePanelHasNoRail() {
        assertThat(Actions.targetRail(content(), Optional.empty())).isEmpty();
    }

    // ---- planned adds ----

    @Test
    void addRailPlansTheCommandWithAFreshIdAndSelectsIt() {
        Actions.Planned plan = new Actions(sequence()).addRail();
        assertThat(plan.label()).isEqualTo("editor.history.addRail");
        assertThat(plan.created()).contains(new ItemRef(ItemRef.Kind.RAIL, id(1000)));
        PanelContent out = run(content(), plan.command());
        assertThat(out.rails()).extracting(Rail::id).containsExactly(id(1000));
        assertThat(out.rails().get(0).spacingTenths()).isEqualTo(Limits.DEFAULT_RAIL_SPACING_TENTHS);
    }

    @ParameterizedTest
    @EnumSource(DeviceStyle.class)
    void addDevicePlacesTheNewDeviceAtTheFirstFreeOffset(DeviceStyle style) {
        PanelContent c = withRails(content(), rail(10, 150, dev(20, 0, 3, 1)));
        Rail rail = c.rails().get(0);
        Actions.Planned plan = new Actions(sequence()).addDevice(c, rail, style, Phases.ONE);
        PanelContent out = run(c, plan.command());
        Device added = (Device) out.rails().get(0).elements().stream().filter(e -> e.id().equals(id(1000))).findFirst().orElseThrow();
        assertThat(added.offsetModules()).isEqualTo(3);
        assertThat(added.style()).isEqualTo(style);
        assertThat(plan.created()).contains(new ItemRef(ItemRef.Kind.ELEMENT, id(1000)));
        assertThat(plan.label()).startsWith("editor.history.add");
    }

    @Test
    void addDeviceHistoryLabelsAreDistinctPerStyle() {
        PanelContent c = withRails(content(), rail(10, 150));
        List<String> labels = Stream.of(DeviceStyle.values())
                .map(s -> new Actions(sequence()).addDevice(c, c.rails().get(0), s, Phases.ONE).label()).toList();
        assertThat(labels).doesNotHaveDuplicates().contains("editor.history.addBreaker", "editor.history.addRcd",
                "editor.history.addVoltageRelay", "editor.history.addRcbo", "editor.history.addSwitch",
                "editor.history.addContactor", "editor.history.addImpulseRelay");
    }

    @Test
    void addDeviceInThreePhaseModeUsesTheThreePhaseDefaults() {
        PanelContent c = withRails(content(), rail(10, 150));
        Actions.Planned plan = new Actions(sequence()).addDevice(c, c.rails().get(0), DeviceStyle.VOLTAGE_RELAY, Phases.THREE);
        Device added = (Device) run(c, plan.command()).rails().get(0).elements().get(0);
        assertThat(added.widthModules()).isEqualTo(4);
        assertThat(added.poles()).extracting(Pole::transit).containsExactly(false, false, false, true);
    }

    @Test
    void addDeviceIsRejectedWithNoRoomWhenTheRailIsFullAndPlansNothingToSelect() {
        PanelContent c = EditorFixtures.withWidth(withRails(content(), rail(10, 150, dev(20, 0, 24, 1))), 24);
        Actions.Planned plan = new Actions(sequence()).addDevice(c, c.rails().get(0), DeviceStyle.BREAKER, Phases.ONE);
        assertThat(plan.created()).isEmpty();
        assertThat(rejection(c, plan.command())).isEqualTo(Rejection.NO_ROOM);
    }

    @Test
    void addDeviceIsRejectedWithNoRoomWhenOnlyAGapNarrowerThanTheDeviceIsLeft() {
        PanelContent c = EditorFixtures.withWidth(withRails(content(), rail(10, 150, dev(20, 0, 23, 1))), 24);
        // one free module: a 1-module breaker fits, a 2-module RCD does not
        assertThat(new Actions(sequence()).addDevice(c, c.rails().get(0), DeviceStyle.BREAKER, Phases.ONE).command()
                .apply(c).ok()).isTrue();
        Actions.Planned rcd = new Actions(sequence()).addDevice(c, c.rails().get(0), DeviceStyle.RCD, Phases.ONE);
        assertThat(rejection(c, rcd.command())).isEqualTo(Rejection.NO_ROOM);
    }

    @ParameterizedTest
    @EnumSource(AccessoryType.class)
    void addAccessoryPlansTheTypeWithItsLabelAndDefaultWidth(AccessoryType type) {
        PanelContent c = withRails(content(), rail(10, 150));
        Actions.Planned plan = new Actions(sequence()).addAccessory(c, c.rails().get(0), type, Phases.THREE);
        Accessory added = (Accessory) run(c, plan.command()).rails().get(0).elements().get(0);
        assertThat(added.type()).isEqualTo(type);
        assertThat(plan.label()).isEqualTo(switch (type) {
            case SPD -> "editor.history.addSpd";
            case SOCKET -> "editor.history.addSocket";
            case LAMP -> "editor.history.addLamp";
        });
    }

    @Test
    void addAccessoryIsRejectedWithNoRoomWhenItDoesNotFit() {
        PanelContent c = EditorFixtures.withWidth(withRails(content(), rail(10, 150, dev(20, 0, 22, 1))), 24);
        Actions.Planned socket = new Actions(sequence()).addAccessory(c, c.rails().get(0), AccessoryType.SOCKET, Phases.ONE);
        assertThat(rejection(c, socket.command())).isEqualTo(Rejection.NO_ROOM);
        assertThat(socket.created()).isEmpty();
    }

    @Test
    void addAtsPlansTheAtsAtTheFirstFreeOffsetAndNoRoomOtherwise() {
        PanelContent c = EditorFixtures.withWidth(withRails(content(), rail(10, 150, dev(20, 0, 1, 1))), 24);
        Actions.Planned plan = new Actions(sequence()).addAts(c, c.rails().get(0), Phases.THREE);
        Ats added = (Ats) run(c, plan.command()).rails().get(0).elements().stream()
                .filter(e -> e instanceof Ats).findFirst().orElseThrow();
        assertThat(added.offsetModules()).isEqualTo(1);
        assertThat(added.widthModules()).isEqualTo(4);
        assertThat(plan.label()).isEqualTo("editor.history.addAts");
        PanelContent tight = EditorFixtures.withWidth(withRails(content(), rail(10, 150, dev(20, 0, 23, 1))), 24);
        assertThat(rejection(tight, new Actions(sequence()).addAts(tight, tight.rails().get(0), Phases.ONE).command()
        )).isEqualTo(Rejection.NO_ROOM);
    }

    @Test
    void addRailBlockPlansAOneModuleBlockAtTheFirstFreeOffset() {
        PanelContent c = withRails(content(), rail(10, 150, dev(20, 0, 2, 1)));
        Actions.Planned plan = new Actions(sequence()).addRailBlock(c, c.rails().get(0));
        TerminalBlock added = run(c, plan.command()).rails().get(0).terminalBlocks().get(0);
        assertThat(added.offsetModules()).isEqualTo(2);
        assertThat(added.widthModules()).isEqualTo(1);
        assertThat(added.terminalCount()).isEqualTo(2);
        assertThat(plan.created()).contains(new ItemRef(ItemRef.Kind.BLOCK, id(1000)));
    }

    @Test
    void addRailBlockIsRejectedWithNoRoomOnAFullRail() {
        PanelContent c = EditorFixtures.withWidth(withRails(content(), rail(10, 150, dev(20, 0, 24, 1))), 24);
        assertThat(rejection(c, new Actions(sequence()).addRailBlock(c, c.rails().get(0)).command())).isEqualTo(Rejection.NO_ROOM);
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void addRowBlockPlansTheBlockInTheRequestedRowAtTheFirstFreeOffset(Row row) {
        PanelContent c = row == Row.TOP ? withRows(content(), List.of(rowBlock(50, 0, 2)), List.of())
                : withRows(content(), List.of(), List.of(rowBlock(50, 0, 2)));
        Actions.Planned plan = new Actions(sequence()).addRowBlock(c, row);
        PanelContent out = run(c, plan.command());
        assertThat(out.row(row)).extracting(TerminalBlock::offsetModules).containsExactly(0, 1);
        assertThat(plan.label()).isEqualTo(row == Row.TOP ? "editor.history.addRowBlockTop" : "editor.history.addRowBlockBottom");
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void addRowBlockIsRejectedWithRowNoRoomWhenTheRowIsFull(Row row) {
        PanelContent base = EditorFixtures.withWidth(content(), 2);
        List<TerminalBlock> full = List.of(rowBlock(50, 0, 1), rowBlock(51, 1, 1));
        PanelContent c = row == Row.TOP ? withRows(base, full, List.of()) : withRows(base, List.of(), full);
        Actions.Planned plan = new Actions(sequence()).addRowBlock(c, row);
        assertThat(rejection(c, plan.command())).isEqualTo(Rejection.ROW_NO_ROOM);
        assertThat(plan.created()).isEmpty();
    }

    @Test
    void addBusbarPlansABusbarOfTheTypeAnchoredAtTheSelectedDevice() {
        PanelContent c = withRails(content(), rail(10, 150, dev(20, 0, 1, 1), dev(21, 1, 1, 1)));
        for (BusbarType type : BusbarType.values()) {
            Actions.Planned plan = new Actions(sequence()).addBusbar(type, id(20));
            PanelContent out = run(c, plan.command());
            assertThat(out.rails().get(0).busbars().get(0).type()).isEqualTo(type);
            assertThat(plan.created()).contains(new ItemRef(ItemRef.Kind.BUSBAR, id(1000)));
            assertThat(plan.label()).isEqualTo("editor.history.addBusbar" + type.code());
        }
    }

    @Test
    void addBusbarOnALoneDeviceIsRejectedWithNoRoom() {
        PanelContent c = withRails(content(), rail(10, 150, dev(20, 0, 1, 1)));
        assertThat(rejection(c, new Actions(sequence()).addBusbar(BusbarType.L, id(20)).command()))
                .isEqualTo(Rejection.BUSBAR_NO_ROOM);
    }

    @Test
    void addInputAndOutputCablePlanTwoBrownBlueWiresWithConsecutiveIds() {
        Actions.Planned in = new Actions(sequence()).addInputCable();
        PanelContent withIn = run(content(), in.command());
        assertThat(withIn.inputCables().get(1).id()).isEqualTo(id(1000));
        assertThat(withIn.inputCables().get(1).wires()).extracting(w -> w.id()).containsExactly(id(1001), id(1002));
        assertThat(in.created()).contains(new ItemRef(ItemRef.Kind.INPUT_CABLE, id(1000)));
        assertThat(in.label()).isEqualTo("editor.history.addInputCable");
        Actions.Planned out = new Actions(sequence()).addOutputCable();
        OutputCable cable = run(content(), out.command()).outputCables().get(0);
        assertThat(cable.wires()).hasSize(2);
        assertThat(out.created()).contains(new ItemRef(ItemRef.Kind.OUTPUT_CABLE, id(1000)));
        assertThat(out.label()).isEqualTo("editor.history.addOutputCable");
    }

    @Test
    void theTwentyFirstInputCableIsRejectedAsALimit() {
        PanelContent c = EditorFixtures.content(24, IntStream.range(0, 20).mapToObj(i -> inputCable(100 + i, 200 + i)).toList(),
                List.of(), List.of());
        CommandResult.Rejected r = rejected(c, new Actions(sequence()).addInputCable().command());
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("input cables");
    }

    // ---- planned removals ----

    @Test
    void removeDispatchesEveryKindToItsCommandAndSelectsNothing() {
        PanelContent w = world();
        record Case(ItemRef ref, String label) {
        }
        List<Case> cases = List.of(
                new Case(new ItemRef(ItemRef.Kind.RAIL, id(11)), "editor.history.removeRail"),
                new Case(new ItemRef(ItemRef.Kind.ELEMENT, id(21)), "editor.history.removeElement"),
                new Case(new ItemRef(ItemRef.Kind.BLOCK, id(40)), "editor.history.removeBlock"),
                new Case(new ItemRef(ItemRef.Kind.OUTPUT_CABLE, id(4)), "editor.history.removeOutputCable"),
                new Case(new ItemRef(ItemRef.Kind.CABLE_WIRE, id(3)), "editor.history.removeCableWire"),
                new Case(new ItemRef(ItemRef.Kind.WIRE, id(30)), "editor.history.removeWire"));
        for (Case c : cases) {
            Actions.Planned plan = Actions.remove(c.ref());
            assertThat(plan.label()).isEqualTo(c.label());
            assertThat(plan.created()).isEmpty();
            PanelContent out = run(w, plan.command());
            assertThat(new EditorSession(out, false).exists(c.ref())).as(c.ref().toString()).isFalse();
        }
    }

    @Test
    void removingABusbarAndAnInputCableGoThroughTheirCommands() {
        PanelContent c = withRails(Edit.withInputCables(content(), List.of(inputCable(1, 2), inputCable(6, 7))),
                rail(10, 150, List.of(dev(20, 0, 1, 1), dev(21, 1, 1, 1)), List.of(EditorFixtures.busbar(60, BusbarType.L, 20, 2))));
        Actions.Planned bus = Actions.remove(new ItemRef(ItemRef.Kind.BUSBAR, id(60)));
        assertThat(bus.label()).isEqualTo("editor.history.removeBusbar");
        assertThat(run(c, bus.command()).rails().get(0).busbars()).isEmpty();
        Actions.Planned cable = Actions.remove(new ItemRef(ItemRef.Kind.INPUT_CABLE, id(6)));
        assertThat(cable.label()).isEqualTo("editor.history.removeInputCable");
        assertThat(run(c, cable.command()).inputCables()).hasSize(1);
    }

    @Test
    void removingTheLastInputCableThroughAnActionIsRejected() {
        Actions.Planned plan = Actions.remove(new ItemRef(ItemRef.Kind.INPUT_CABLE, id(1)));
        assertThat(rejection(content(), plan.command())).isEqualTo(Rejection.LAST_INPUT_CABLE);
    }

    @Test
    void aRejectingCommandAlwaysRefuses() {
        assertThat(rejection(content(), Command.rejecting(Rejection.OVERLAP))).isEqualTo(Rejection.OVERLAP);
    }

    // ---- wrapped output lines and the coordinate range ----

    private static PanelContent tall() {
        List<OutputCable> outputs = IntStream.range(0, 100)
                .mapToObj(i -> outputCable(100 + i, 1000 + i * 10, 1001 + i * 10, 1002 + i * 10, 1003 + i * 10)).toList();
        PanelContent c = new PanelContent(60, CableSide.LEFT, CableSide.TOP, List.of(inputCable(1, 2)), outputs, List.of(),
                List.of(), List.of(rail(10, 99_000)), List.of());
        return c;
    }

    @Test
    void aRailWidthThatKeepsTheWrappedOutputLinesInRangeIsAccepted() {
        assertThat(run(tall(), RailCommands.setRailWidth(30)).railWidthModules()).isEqualTo(30);
    }

    @Test
    void aNarrowerRailWhoseWrappedOutputLinesPushTheDrawingOutOfRangeIsRejected() {
        CommandResult.Rejected r = rejected(tall(), RailCommands.setRailWidth(1));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("coordinates");
    }
}
