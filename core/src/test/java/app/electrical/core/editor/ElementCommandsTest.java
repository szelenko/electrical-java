package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.autoOf;
import static app.electrical.core.editor.EditorFixtures.bendsOf;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.diagonalWires;
import static app.electrical.core.editor.EditorFixtures.elementOf;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.labelled;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.out;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.runResult;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.wireOf;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.Ats;
import app.electrical.core.model.AtsState;
import app.electrical.core.model.Device;
import app.electrical.core.model.Element;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Pole;
import app.electrical.core.model.Row;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Element commands: add, update, pole transit, remove, toggle, move and copy. */
class ElementCommandsTest {

    private final PanelContent world = world();
    private final String r1 = id(10);

    private static ElementPatch patch() {
        return ElementPatch.none();
    }

    private List<String> elementIds(PanelContent c, int railIndex) {
        return c.rails().get(railIndex).elements().stream().map(Element::id).toList();
    }

    // ---- addElement ----

    @Test
    void addElementInsertsKeepingTheRailOrderedByOffset() {
        PanelContent next = run(world, ElementCommands.addElement(r1, dev(22, 2, 2, 2)));
        assertThat(elementIds(next, 0)).containsExactly(id(20), id(22), id(21));
        assertThat(next.rails().get(1)).isSameAs(world.rails().get(1));
        assertThat(next.wires()).isSameAs(world.wires());
    }

    @Test
    void addElementAcceptsTouchingNeighboursAndTheRailEnd() {
        assertThat(ElementCommands.addElement(r1, dev(22, 2, 2, 2)).apply(world).ok()).isTrue();
        assertThat(ElementCommands.addElement(r1, dev(22, 22, 2, 2)).apply(world).ok()).isTrue();
    }

    static Stream<Arguments> addRejections() {
        return Stream.of(
                Arguments.of("overlapping an element", dev(22, 1, 2, 2), Rejection.OVERLAP),
                Arguments.of("overlapping a terminal block", dev(22, 7, 2, 2), Rejection.OVERLAP),
                Arguments.of("past the rail end", dev(22, 23, 2, 2), Rejection.OUT_OF_RAIL),
                Arguments.of("a negative offset", dev(22, -1, 2, 2), Rejection.NEGATIVE_OFFSET),
                Arguments.of("5 poles on 1 module", dev(22, 2, 1, 5), Rejection.TOO_NARROW_FOR_POLES),
                Arguments.of("0 poles", dev(22, 2, 1, 0), Rejection.TOO_NARROW_FOR_POLES),
                Arguments.of("an existing id", dev(20, 2, 1, 1), Rejection.DUPLICATE_ID),
                Arguments.of("an id used by a cable wire", dev(3, 2, 1, 1), Rejection.DUPLICATE_ID),
                Arguments.of("a 17-character label", labelled(dev(22, 2, 1, 1), "x".repeat(17), ""),
                        Rejection.INVALID),
                Arguments.of("a 7-character marking", labelled(dev(22, 2, 1, 1), "", "x".repeat(7)),
                        Rejection.INVALID),
                Arguments.of("a 17-emoji label", labelled(dev(22, 2, 1, 1), "😀".repeat(17), ""),
                        Rejection.INVALID));
    }

    @ParameterizedTest(name = "addElement rejects {0}")
    @MethodSource("addRejections")
    void addElementRejects(String name, Element element, Rejection reason) {
        assertThat(rejection(world, ElementCommands.addElement(r1, element))).isEqualTo(reason);
    }

    @Test
    void addElementCountsLabelsInCodePointsAndAcceptsAFourPoleOneModuleDevice() {
        Device d = labelled(dev(22, 2, 1, 4), "😀".repeat(16), "ABCDEF");
        assertThat(ElementCommands.addElement(r1, d).apply(world).ok()).isTrue();
    }

    @Test
    void addElementRejectsAnUnknownRail() {
        assertThat(rejection(world, ElementCommands.addElement(id(99), dev(22, 2, 1, 1))))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void addElementRejectsAnAtsNarrowerThanTwoModules() {
        assertThat(rejection(world, ElementCommands.addElement(r1, EditorFixtures.ats(22, 10, 1, 1))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_ATS);
        assertThat(ElementCommands.addElement(r1, EditorFixtures.ats(22, 10, 2, 1)).apply(world).ok()).isTrue();
    }

    // ---- updateElement ----

    @Test
    void removingAPoleDeletesOnlyTheWiresOnTheRemovedPole() {
        CommandResult.Applied res = runResult(world, ElementCommands.updateElement(id(20), patch().withPoleCount(1)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(wireIds(res.content())).containsExactly(id(30), id(32), id(33));
        assertThat(((Device) elementOf(res.content(), 20)).poles()).hasSize(1);
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void reducingThePolesReroutesTheWireWhoseTerminalMoved() {
        PanelContent out = run(world, ElementCommands.updateElement(id(20), patch().withPoleCount(1)));
        // the single pole now sits at the element centre: floor((350 + 1) / 2) = 175 -> x 375
        assertThat(Terminals.endpointPoint(layout(out), in(20, 0)).orElseThrow()).isEqualTo(p(375, 1900));
        assertThat(bendsOf(out, 30)).containsExactly(p(100, 1100), p(375, 1100));
        assertThat(wireOf(out, 32)).isSameAs(wireOf(world, 32)); // untouched wire keeps its identity
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void addingPolesAppendsNonTransitPolesAndRemovesNoWire() {
        CommandResult.Applied res = runResult(world,
                ElementCommands.updateElement(id(20), patch().withPoleCount(4).withWidth(1)));
        assertThat(res.removedWires()).isZero();
        assertThat(((Device) elementOf(res.content(), 20)).poles())
                .containsExactly(new Pole(false), new Pole(false), new Pole(false), new Pole(false));
    }

    @Test
    void growingKeepsTheExistingPolesAndTheirTransitFlags() {
        PanelContent withTransit = run(world, ElementCommands.setPoleTransit(id(20), 1, true));
        PanelContent out = run(withTransit, ElementCommands.updateElement(id(20), patch().withPoleCount(3)));
        assertThat(((Device) elementOf(out, 20)).poles())
                .containsExactly(new Pole(false), new Pole(true), new Pole(false));
    }

    @Test
    void wideningWithinTheFreeSpaceReroutesTheWiresOnItsPoles() {
        PanelContent out = run(world, ElementCommands.updateElement(id(20), patch().withWidth(4)));
        assertThat(Terminals.endpointPoint(layout(out), in(20, 0)).orElseThrow()).isEqualTo(p(200 + 175, 1900));
        assertThat(bendsOf(out, 30)).isEqualTo(autoOf(out, 30));
        assertThat(diagonalWires(out)).isEmpty();
    }

    static Stream<Arguments> updateRejections() {
        return Stream.of(
                Arguments.of("widening into the next element", patch().withWidth(5), Rejection.OVERLAP),
                Arguments.of("widening past the rail", patch().withWidth(25), Rejection.OUT_OF_RAIL),
                Arguments.of("width 0", patch().withWidth(0), Rejection.INVALID_SIZE),
                Arguments.of("9 poles on 2 modules", patch().withPoleCount(9), Rejection.TOO_NARROW_FOR_POLES),
                Arguments.of("5 poles when shrinking to 1 module", patch().withWidth(1).withPoleCount(5),
                        Rejection.TOO_NARROW_FOR_POLES),
                Arguments.of("0 poles", patch().withPoleCount(0), Rejection.INVALID),
                Arguments.of("a 17-character label", patch().withLabel("x".repeat(17)), Rejection.INVALID),
                Arguments.of("a 7-character marking", patch().withMarking("x".repeat(7)), Rejection.INVALID));
    }

    @ParameterizedTest(name = "updateElement rejects {0}")
    @MethodSource("updateRejections")
    void updateElementRejects(String name, ElementPatch patch, Rejection reason) {
        assertThat(rejection(world, ElementCommands.updateElement(id(20), patch))).isEqualTo(reason);
    }

    @Test
    void shrinkingBelowCeilPolesOverFourIsRejected() {
        PanelContent five = run(world, ElementCommands.updateElement(id(20), patch().withPoleCount(5).withWidth(2)));
        assertThat(rejection(five, ElementCommands.updateElement(id(20), patch().withWidth(1))))
                .isEqualTo(Rejection.TOO_NARROW_FOR_POLES);
        assertThat(ElementCommands.updateElement(id(20), patch().withWidth(2)).apply(five).ok()).isTrue();
    }

    @Test
    void aTextOnlyEditKeepsAllOtherSubtreesShared() {
        PanelContent next = run(world, ElementCommands.updateElement(id(20), patch().withLabel("QF1").withMarking("Q1")));
        assertThat(next.wires()).isSameAs(world.wires());
        assertThat(next.rails().get(1)).isSameAs(world.rails().get(1));
        assertThat(next.rails().get(0).elements().get(1)).isSameAs(world.rails().get(0).elements().get(1));
        assertThat(next.rails().get(0).terminalBlocks()).isSameAs(world.rails().get(0).terminalBlocks());
        assertThat(elementOf(next, 20).label()).isEqualTo("QF1");
        assertThat(elementOf(next, 20).marking()).isEqualTo("Q1");
    }

    @Test
    void togglingOnOffThroughAPatchChangesOnlyThatElement() {
        PanelContent next = run(world, ElementCommands.updateElement(id(21), patch().withOn(false)));
        assertThat(((Device) elementOf(next, 21)).on()).isFalse();
        assertThat(next.rails().get(0).elements().get(0)).isSameAs(world.rails().get(0).elements().get(0));
        assertThat(next.wires()).isSameAs(world.wires());
    }

    @Test
    void swappingTheSidesKeepsTheWiresOnTheSameLogicalTerminalsAndFlipsTheirRoutes() {
        CommandResult.Applied res = runResult(world,
                ElementCommands.updateElement(id(20), patch().withSidesSwapped(true)));
        assertThat(res.removedWires()).isZero();
        assertThat(wireOf(res.content(), 30).end()).isEqualTo(in(20, 0));
        assertThat(wireOf(res.content(), 31).start()).isEqualTo(out(20, 1));
        // input now at the bottom edge (288, 2800), leaving down: both stubs go down (2800 + 100)
        assertThat(bendsOf(res.content(), 30)).containsExactly(p(100, 2900), p(288, 2900));
        // output now at the top edge (463, 1900), leaving up; B1.t2 is entered horizontally from the left
        assertThat(bendsOf(res.content(), 31)).containsExactly(p(463, 1800), p(1525, 1800), p(1525, 2088));
        assertThat(diagonalWires(res.content())).isEmpty();
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void anUnchangedPatchReturnsTheSameContent() {
        assertThat(run(world, ElementCommands.updateElement(id(20),
                patch().withWidth(2).withLabel("").withOn(true)))).isSameAs(world);
        assertThat(run(world, ElementCommands.updateElement(id(20), patch()))).isSameAs(world);
    }

    @Test
    void updateElementRejectsAnUnknownElement() {
        assertThat(rejection(world, ElementCommands.updateElement(id(99), patch().withOn(false))))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void anAtsPatchWithDeviceOnlyFieldsIsRejected() {
        PanelContent c = withRails(content(), rail(10, 150, EditorFixtures.ats(20, 0, 2, 1)));
        for (ElementPatch bad : List.of(patch().withPoleCount(2), patch().withOn(false),
                patch().withStyle(app.electrical.core.model.DeviceStyle.RCD))) {
            assertThat(rejection(c, ElementCommands.updateElement(id(20), bad))).isEqualTo(Rejection.INVALID);
        }
    }

    @Test
    void aDevicePatchWithAtsOrAccessoryFieldsIsRejected() {
        assertThat(rejection(world, ElementCommands.updateElement(id(20), patch().withState(AtsState.B))))
                .isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, ElementCommands.updateElement(id(20),
                patch().withPhases(app.electrical.core.model.Phases.THREE)))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void anAtsStateChangesThroughAPatch() {
        PanelContent c = withRails(content(), rail(10, 150, EditorFixtures.ats(20, 0, 2, 1)));
        PanelContent out = run(c, ElementCommands.updateElement(id(20), patch().withState(AtsState.B)));
        assertThat(((Ats) elementOf(out, 20)).state()).isEqualTo(AtsState.B);
    }

    // ---- setPoleTransit ----

    @Test
    void settingTransitTogglesOnePoleAndNothingElse() {
        PanelContent next = run(world, ElementCommands.setPoleTransit(id(20), 1, true));
        assertThat(((Device) elementOf(next, 20)).poles()).containsExactly(new Pole(false), new Pole(true));
        assertThat(next.wires()).isSameAs(world.wires());
        assertThat(next.rails().get(1)).isSameAs(world.rails().get(1));
    }

    @Test
    void settingTheSameTransitFlagIsANoOp() {
        assertThat(run(world, ElementCommands.setPoleTransit(id(20), 0, false))).isSameAs(world);
    }

    @Test
    void setPoleTransitRejectsUnknownElementAndPoleIndexOutOfRange() {
        assertThat(rejection(world, ElementCommands.setPoleTransit(id(99), 0, true))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(world, ElementCommands.setPoleTransit(id(20), 2, true))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(world, ElementCommands.setPoleTransit(id(20), -1, true))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void setPoleTransitRejectsAnAts() {
        PanelContent c = withRails(content(), rail(10, 150, EditorFixtures.ats(20, 0, 2, 1)));
        assertThat(rejection(c, ElementCommands.setPoleTransit(id(20), 0, true))).isEqualTo(Rejection.INVALID);
    }

    // ---- removeElement ----

    @Test
    void removingAnElementDeletesEveryWireOnAnyOfItsPoles() {
        CommandResult.Applied res = runResult(world, ElementCommands.removeElement(id(20)));
        assertThat(res.removedWires()).isEqualTo(2);
        assertThat(res.content().wires()).containsExactly(world.wires().get(2), world.wires().get(3));
        assertThat(elementIds(res.content(), 0)).containsExactly(id(21));
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void removeElementRejectsAnUnknownElement() {
        assertThat(rejection(world, ElementCommands.removeElement(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- toggleElement ----

    @Test
    void togglingADeviceFlipsItsState() {
        PanelContent off = run(world, ElementCommands.toggleElement(id(20)));
        assertThat(((Device) elementOf(off, 20)).on()).isFalse();
        assertThat(((Device) elementOf(run(off, ElementCommands.toggleElement(id(20))), 20)).on()).isTrue();
    }

    @Test
    void togglingAnAtsCyclesAOffBA() {
        PanelContent c = withRails(content(), rail(10, 150, EditorFixtures.ats(20, 0, 2, 1)));
        PanelContent off = run(c, ElementCommands.toggleElement(id(20)));
        PanelContent b = run(off, ElementCommands.toggleElement(id(20)));
        PanelContent a = run(b, ElementCommands.toggleElement(id(20)));
        assertThat(((Ats) elementOf(off, 20)).state()).isEqualTo(AtsState.OFF);
        assertThat(((Ats) elementOf(b, 20)).state()).isEqualTo(AtsState.B);
        assertThat(((Ats) elementOf(a, 20)).state()).isEqualTo(AtsState.A);
    }

    @Test
    void toggleElementRejectsAnUnknownElementAndAnAccessory() {
        assertThat(rejection(world, ElementCommands.toggleElement(id(99)))).isEqualTo(Rejection.NOT_FOUND);
        PanelContent c = withRails(content(), rail(10, 150, EditorFixtures.accessory(20, 0,
                app.electrical.core.model.AccessoryType.LAMP, 1, 1)));
        assertThat(rejection(c, ElementCommands.toggleElement(id(20)))).isEqualTo(Rejection.INVALID);
    }

    // ---- moveItem ----

    @Test
    void movingAnElementWithinItsRailReroutesTheWiresOnItsPoles() {
        PanelContent out = run(world, ElementCommands.moveItem(id(21), r1, 6));
        assertThat(elementOf(out, 21).offsetModules()).isEqualTo(6);
        assertThat(bendsOf(out, 33)).containsExactly(p(125, 3013), p(125, 1800), p(1338, 1800));
        assertThat(wireOf(out, 30)).isSameAs(wireOf(world, 30));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void movingKeepsTheRailOrderedByOffsetWhenAnItemJumpsOverAnother() {
        PanelContent out = run(world, ElementCommands.moveItem(id(20), r1, 6)); // E1 [6,8) is now right of E2 [4,5)
        assertThat(elementIds(out, 0)).containsExactly(id(21), id(20));
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void movingToAnotherRailKeepsTheIdAndReroutesItsWires() {
        CommandResult.Applied res = runResult(world, ElementCommands.moveItem(id(21), id(11), 4));
        PanelContent out = res.content();
        assertThat(res.removedWires()).isZero();
        assertThat(elementIds(out, 0)).containsExactly(id(20));
        assertThat(elementIds(out, 1)).containsExactly(id(21));
        assertThat(elementOf(out, 21).offsetModules()).isEqualTo(4);
        assertThat(bendsOf(out, 33)).containsExactly(p(125, 3013), p(125, 2800), p(988, 2800));
        assertThat(wireIds(out)).isEqualTo(wireIds(world));
        assertThat(diagonalWires(out)).isEmpty();
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void movingATerminalBlockToAnotherRailKeepsItsIdAndItsWiresFollow() {
        PanelContent out = run(world, ElementCommands.moveItem(id(40), id(11), 5));
        assertThat(out.rails().get(0).terminalBlocks()).isEmpty();
        assertThat(out.rails().get(1).terminalBlocks()).extracting(b -> b.id()).containsExactly(id(41), id(40));
        assertThat(Terminals.endpointPoint(layout(out), term(40, 0)).orElseThrow())
                .isEqualTo(p(200 + 5 * 175 + 25, 2938));
        assertThat(bendsOf(out, 31)).isEqualTo(autoOf(out, 31));
        assertThat(bendsOf(out, 32)).isEqualTo(autoOf(out, 32));
        assertThat(diagonalWires(out)).isEmpty();
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void aMoveWithinOneRailLeavesTheOtherRailAndTheCablesUntouched() {
        PanelContent out = run(world, ElementCommands.moveItem(id(21), r1, 6));
        assertThat(out.rails().get(1)).isSameAs(world.rails().get(1));
        assertThat(out.inputCables()).isSameAs(world.inputCables());
    }

    @Test
    void movingToTheCurrentPlaceIsANoOpReturningTheSameContent() {
        assertThat(run(world, ElementCommands.moveItem(id(21), r1, 4))).isSameAs(world);
    }

    static Stream<Arguments> moveRejections() {
        return Stream.of(
                Arguments.of("onto a neighbour", 20, 10, 3, Rejection.OVERLAP),
                Arguments.of("onto a block of the target rail", 21, 11, 0, Rejection.OVERLAP),
                Arguments.of("past the rail end", 21, 10, 24, Rejection.OUT_OF_RAIL),
                Arguments.of("to a negative offset", 21, 10, -1, Rejection.NEGATIVE_OFFSET),
                Arguments.of("to an unknown rail", 21, 99, 4, Rejection.NOT_FOUND),
                Arguments.of("an unknown item", 99, 10, 4, Rejection.NOT_FOUND),
                Arguments.of("a rail id as the item", 10, 10, 4, Rejection.NOT_FOUND));
    }

    @ParameterizedTest(name = "moveItem rejects moving {0}")
    @MethodSource("moveRejections")
    void moveItemRejects(String name, int item, int target, int offset, Rejection reason) {
        assertThat(rejection(world, ElementCommands.moveItem(id(item), id(target), offset))).isEqualTo(reason);
    }

    @Test
    void aMoveOntoANarrowerPanelRailIsRejectedAtTheEdgeAndAcceptedInside() {
        PanelContent narrow = EditorFixtures.withWidth(world, 3);
        assertThat(rejection(narrow, ElementCommands.moveItem(id(21), id(11), 3))).isEqualTo(Rejection.OUT_OF_RAIL);
        assertThat(ElementCommands.moveItem(id(21), id(11), 2).apply(narrow).ok()).isTrue();
    }

    @Test
    void aRejectedMoveCarriesNoContent() {
        CommandResult res = ElementCommands.moveItem(id(20), r1, 3).apply(world);
        assertThat(res).isInstanceOf(CommandResult.Rejected.class);
    }

    @Test
    void moveItemRefusesATerminalRowBlock() {
        PanelContent c = EditorFixtures.withRows(world, List.of(), List.of(EditorFixtures.rowBlock(52, 3, 2)));
        CommandResult.Rejected res = EditorFixtures.rejected(c, ElementCommands.moveItem(id(52), r1, 12));
        assertThat(res.reason()).isEqualTo(Rejection.INVALID);
        assertThat(res.detail()).isEqualTo("row block");
    }

    // ---- copyItem ----

    @Test
    void copyingADeviceKeepsAllSettingsTakesANewIdAndCarriesNoWires() {
        PanelContent c = run(world, ElementCommands.updateElement(id(20), patch().withLabel("QF1").withMarking("Q1")));
        CommandResult.Applied res = runResult(c, ElementCommands.copyItem(id(20), id(70),
                new ElementCommands.CopyTarget.OnRail(id(11)), 6));
        Device copy = (Device) elementOf(res.content(), 70);
        Device source = (Device) elementOf(res.content(), 20);
        assertThat(copy).isEqualTo(new Device(id(70), 6, source.widthModules(), "QF1", "Q1", source.sidesSwapped(),
                source.style(), source.on(), source.poles()));
        assertThat(res.content().wires()).isEqualTo(c.wires());
        assertThat(elementOf(res.content(), 20)).isEqualTo(source);
    }

    @Test
    void aCopyOntoATakenPlaceIsRejectedAndChangesNothing() {
        assertThat(rejection(world, ElementCommands.copyItem(id(20), id(70),
                new ElementCommands.CopyTarget.OnRail(r1), 1))).isEqualTo(Rejection.OVERLAP);
    }

    @Test
    void aCopyMayNotReuseAnExistingId() {
        assertThat(rejection(world, ElementCommands.copyItem(id(20), id(21),
                new ElementCommands.CopyTarget.OnRail(id(11)), 6))).isEqualTo(Rejection.DUPLICATE_ID);
    }

    @Test
    void copyingARailBlockToARailCopiesItsSettingsWithoutWires() {
        PanelContent out = run(world, ElementCommands.copyItem(id(40), id(71),
                new ElementCommands.CopyTarget.OnRail(id(11)), 5));
        assertThat(out.rails().get(1).terminalBlocks()).extracting(b -> b.id()).containsExactly(id(41), id(71));
        assertThat(out.rails().get(1).terminalBlocks().get(1).terminalCount()).isEqualTo(3);
        assertThat(out.wires()).hasSameSizeAs(world.wires());
    }

    @Test
    void copyCrossZoneCombinationsAreRejected() {
        PanelContent c = EditorFixtures.withRows(world, List.of(EditorFixtures.rowBlock(50, 0, 2)), List.of());
        CommandResult.Rejected deviceToRow = EditorFixtures.rejected(c, ElementCommands.copyItem(id(20), id(70),
                new ElementCommands.CopyTarget.InRow(Row.BOTTOM), 12));
        CommandResult.Rejected railBlockToRow = EditorFixtures.rejected(c, ElementCommands.copyItem(id(40), id(70),
                new ElementCommands.CopyTarget.InRow(Row.TOP), 12));
        CommandResult.Rejected rowBlockToRail = EditorFixtures.rejected(c, ElementCommands.copyItem(id(50), id(70),
                new ElementCommands.CopyTarget.OnRail(r1), 12));
        for (CommandResult.Rejected r : List.of(deviceToRow, railBlockToRow, rowBlockToRail)) {
            assertThat(r.reason()).isEqualTo(Rejection.INVALID);
            assertThat(r.detail()).isEqualTo("zone");
        }
    }

    @Test
    void copyOfAnUnknownItemIsRejected() {
        assertThat(rejection(world, ElementCommands.copyItem(id(99), id(70),
                new ElementCommands.CopyTarget.OnRail(r1), 12))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void copyingAnAtsKeepsItsPhasesAndState() {
        Ats source = new Ats(id(20), 0, 4, "A", "M", false, AtsState.B, app.electrical.core.model.Phases.THREE);
        PanelContent c = withRails(content(), rail(10, 150, source));
        PanelContent out = run(c, ElementCommands.copyItem(id(20), id(70), new ElementCommands.CopyTarget.OnRail(id(10)), 6));
        assertThat(elementOf(out, 70)).isEqualTo(new Ats(id(70), 6, 4, "A", "M", false, AtsState.B,
                app.electrical.core.model.Phases.THREE));
    }
}
