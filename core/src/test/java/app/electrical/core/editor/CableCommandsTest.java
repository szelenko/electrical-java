package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.addAuto;
import static app.electrical.core.editor.EditorFixtures.autoOf;
import static app.electrical.core.editor.EditorFixtures.bendsOf;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.diagonalWires;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejected;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.runResult;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.wire;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.wireOf;
import static app.electrical.core.editor.EditorFixtures.withAuto;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.withSides;
import static app.electrical.core.editor.EditorFixtures.withWires;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Direction;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.CableWire;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.Limits;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.OutputLoad;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.WireColour;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Input and output cables, cable wires, the cable sides and the output load. */
class CableCommandsTest {

    private final PanelContent world = world();

    private static InputCable cableWithWires(int n, int... wires) {
        return inputCable(n, wires);
    }

    // ---- input cables ----

    @Test
    void addInputCableAppendsWithoutDisturbingAnything() {
        PanelContent two = run(world, CableCommands.addInputCable(cableWithWires(6, 7)));
        assertThat(two.inputCables()).extracting(InputCable::id).containsExactly(id(1), id(6));
        assertThat(two.wires()).isSameAs(world.wires());
        assertThat(two.rails()).isSameAs(world.rails());
    }

    @Test
    void newCablesUseTheDefaultsAndTwoWiresBrownAndBlue() {
        InputCable in = Creation.newInputCable(id(6), id(7), id(8));
        assertThat(in).isEqualTo(new InputCable(id(6), "", 2300, 5000, 400,
                List.of(new CableWire(id(7), WireColour.BROWN), new CableWire(id(8), WireColour.BLUE))));
        OutputCable out = Creation.newOutputCable(id(6), id(7), id(8));
        assertThat(out).isEqualTo(new OutputCable(id(6), "", "", OutputLoad.SOCKET,
                List.of(new CableWire(id(7), WireColour.BROWN), new CableWire(id(8), WireColour.BLUE))));
    }

    @Test
    void theDefaultCablesAreAcceptedByTheirAddCommandsAndTheResultIsValid() {
        PanelContent c = withRails(content(), rail(10, 150));
        PanelContent withInput = run(c, CableCommands.addInputCable(Creation.newInputCable(id(6), id(7), id(8))));
        PanelContent out = run(withInput, CableCommands.addOutputCable(Creation.newOutputCable(id(9), id(11), id(12))));
        assertThat(out.inputCables().get(1).wires()).hasSize(2);
        assertThat(out.outputCables().get(0).wires()).hasSize(2);
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void aDuplicatedWireIdInANewCableIsRejected() {
        assertThat(rejection(content(), CableCommands.addInputCable(Creation.newInputCable(id(6), id(7), id(7)))))
                .isEqualTo(Rejection.DUPLICATE_ID);
    }

    static Stream<Arguments> inputRejections() {
        return Stream.of(
                Arguments.of("an existing id", new InputCable(id(1), "", 2300, 5000, 400, inputCable(6, 7).wires()),
                        Rejection.DUPLICATE_ID),
                Arguments.of("a wire id that is taken", inputCable(6, 2), Rejection.DUPLICATE_ID),
                Arguments.of("two wires with the same id", inputCable(6, 7, 7), Rejection.DUPLICATE_ID),
                Arguments.of("no wires", inputCable(6), Rejection.LIMIT),
                Arguments.of("5 wires", inputCable(6, 7, 8, 9, 12, 13), Rejection.LIMIT),
                Arguments.of("voltage 0", new InputCable(id(6), "", 0, 5000, 400, inputCable(6, 7).wires()),
                        Rejection.INVALID),
                Arguments.of("voltage above the limit",
                        new InputCable(id(6), "", Limits.MAX_VOLTAGE_TENTHS + 1, 5000, 400, inputCable(6, 7).wires()),
                        Rejection.INVALID),
                Arguments.of("frequency above the limit",
                        new InputCable(id(6), "", 2300, Limits.MAX_FREQUENCY_HUNDREDTHS + 1, 400, inputCable(6, 7).wires()),
                        Rejection.INVALID),
                Arguments.of("negative frequency", new InputCable(id(6), "", 2300, -1, 400, inputCable(6, 7).wires()),
                        Rejection.INVALID),
                Arguments.of("cross-section 0", new InputCable(id(6), "", 2300, 5000, 0, inputCable(6, 7).wires()),
                        Rejection.INVALID),
                Arguments.of("a 17-character label",
                        new InputCable(id(6), "x".repeat(17), 2300, 5000, 400, inputCable(6, 7).wires()),
                        Rejection.INVALID));
    }

    @ParameterizedTest(name = "addInputCable rejects {0}")
    @MethodSource("inputRejections")
    void addInputCableRejects(String name, InputCable cable, Rejection reason) {
        assertThat(rejection(world, CableCommands.addInputCable(cable))).isEqualTo(reason);
    }

    @Test
    void addInputCableAcceptsFourWiresAndASixteenEmojiLabel() {
        assertThat(CableCommands.addInputCable(inputCable(6, 7, 8, 9, 12)).apply(world).ok()).isTrue();
        InputCable emoji = new InputCable(id(6), "😀".repeat(16), 2300, 5000, 400, inputCable(6, 7).wires());
        assertThat(CableCommands.addInputCable(emoji).apply(world).ok()).isTrue();
        InputCable tooLong = new InputCable(id(6), "😀".repeat(17), 2300, 5000, 400, inputCable(6, 7).wires());
        assertThat(rejection(world, CableCommands.addInputCable(tooLong))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void theTwentiethInputCableIsAcceptedAndTheTwentyFirstIsALimit() {
        List<InputCable> nineteen = IntStream.range(0, 19).mapToObj(i -> inputCable(100 + i, 200 + i)).toList();
        PanelContent c = content(24, nineteen, List.of(), List.of());
        PanelContent twenty = run(c, CableCommands.addInputCable(inputCable(300, 301)));
        assertThat(twenty.inputCables()).hasSize(20);
        CommandResult.Rejected r = rejected(twenty, CableCommands.addInputCable(inputCable(400, 401)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("input cables");
    }

    @Test
    void updateInputCableChangesTheRatingAndKeepsTheRestShared() {
        PanelContent c = run(world, CableCommands.updateInputCable(id(1), InputCablePatch.none()
                .withVoltageTenths(4000).withFrequencyHundredths(6000).withCrossSectionHundredths(250)));
        InputCable cable = c.inputCables().get(0);
        assertThat(cable.voltageTenths()).isEqualTo(4000);
        assertThat(cable.frequencyHundredths()).isEqualTo(6000);
        assertThat(cable.crossSectionHundredths()).isEqualTo(250);
        assertThat(c.rails()).isSameAs(world.rails());
        assertThat(c.wires()).isSameAs(world.wires());
    }

    @Test
    void updateInputCableOnlyChangesThePresentFields() {
        PanelContent c = run(world, CableCommands.updateInputCable(id(1), InputCablePatch.none().withVoltageTenths(4000)));
        assertThat(c.inputCables().get(0).voltageTenths()).isEqualTo(4000);
        assertThat(c.inputCables().get(0).frequencyHundredths()).isEqualTo(5000);
    }

    @Test
    void anUnchangedInputCablePatchReturnsTheSameContent() {
        assertThat(run(world, CableCommands.updateInputCable(id(1), InputCablePatch.none().withVoltageTenths(2300))))
                .isSameAs(world);
    }

    @Test
    void updateInputCableRejectsOutOfRangeValuesAndAnUnknownCable() {
        assertThat(rejection(world, CableCommands.updateInputCable(id(1), InputCablePatch.none().withVoltageTenths(0))))
                .isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, CableCommands.updateInputCable(id(1),
                InputCablePatch.none().withVoltageTenths(1_000_000)))).isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, CableCommands.updateInputCable(id(1),
                InputCablePatch.none().withFrequencyHundredths(100_000)))).isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, CableCommands.updateInputCable(id(1),
                InputCablePatch.none().withCrossSectionHundredths(0)))).isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, CableCommands.updateInputCable(id(99), InputCablePatch.none().withVoltageTenths(1))))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void theInputCableLabelChangesWithinSixteenCodePointsWithoutTouchingWires() {
        PanelContent c = run(world, CableCommands.updateInputCable(id(1), InputCablePatch.none().withLabel("Ввід")));
        assertThat(c.inputCables().get(0).label()).isEqualTo("Ввід");
        assertThat(c.wires()).isSameAs(world.wires());
        assertThat(c.rails()).isSameAs(world.rails());
        assertThat(rejection(world, CableCommands.updateInputCable(id(1), InputCablePatch.none().withLabel("x".repeat(17)))))
                .isEqualTo(Rejection.INVALID);
        assertThat(run(world, CableCommands.updateInputCable(id(1), InputCablePatch.none().withLabel("")))).isSameAs(world);
    }

    @Test
    void theLastInputCableCannotBeRemoved() {
        assertThat(rejection(world, CableCommands.removeInputCable(id(1)))).isEqualTo(Rejection.LAST_INPUT_CABLE);
    }

    @Test
    void removingAnInputCableCascadesItsWiresAndReroutesWiresOnCablesThatShiftedLeft() {
        PanelContent two = run(world, CableCommands.addInputCable(cableWithWires(6, 7)));
        PanelContent wired = run(two, addAuto(34, cw(7), in(20, 1)));
        CommandResult.Applied res = runResult(wired, CableCommands.removeInputCable(id(1)));
        assertThat(res.removedWires()).isEqualTo(1); // W1 on cw2
        assertThat(res.content().inputCables()).extracting(InputCable::id).containsExactly(id(6));
        assertThat(wireIds(res.content())).containsExactly(id(31), id(32), id(33), id(34));
        // the C2 wire moved from x=350 to x=100
        assertThat(Terminals.endpointPoint(layout(res.content()), cw(7)).orElseThrow()).isEqualTo(p(100, 300));
        assertThat(bendsOf(res.content(), 34)).isEqualTo(autoOf(res.content(), 34));
        assertThat(diagonalWires(res.content())).isEmpty();
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void removeInputCableRejectsAnUnknownCable() {
        PanelContent two = run(world, CableCommands.addInputCable(cableWithWires(6, 7)));
        assertThat(rejection(two, CableCommands.removeInputCable(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- output cables ----

    @Test
    void addOutputCableAppendsAndKeepsTheRailsShared() {
        PanelContent out = run(world, CableCommands.addOutputCable(outputCable(6, 7)));
        assertThat(out.outputCables()).extracting(OutputCable::id).containsExactly(id(4), id(6));
        assertThat(out.rails()).isSameAs(world.rails());
    }

    @Test
    void addOutputCableRejectsNoWiresFiveWiresATakenIdAndTooLongTexts() {
        assertThat(rejection(world, CableCommands.addOutputCable(outputCable(6)))).isEqualTo(Rejection.LIMIT);
        assertThat(rejection(world, CableCommands.addOutputCable(outputCable(6, 7, 8, 9, 12, 13)))).isEqualTo(Rejection.LIMIT);
        assertThat(rejection(world, CableCommands.addOutputCable(outputCable(4, 7)))).isEqualTo(Rejection.DUPLICATE_ID);
        OutputCable longDescription = new OutputCable(id(6), "", "x".repeat(256), OutputLoad.SOCKET, outputCable(6, 7).wires());
        assertThat(rejection(world, CableCommands.addOutputCable(longDescription))).isEqualTo(Rejection.INVALID);
        OutputCable emoji256 = new OutputCable(id(6), "", "😀".repeat(256), OutputLoad.SOCKET,
                outputCable(6, 7).wires());
        assertThat(rejection(world, CableCommands.addOutputCable(emoji256))).isEqualTo(Rejection.INVALID);
        OutputCable longLabel = new OutputCable(id(6), "x".repeat(17), "", OutputLoad.SOCKET, outputCable(6, 7).wires());
        assertThat(rejection(world, CableCommands.addOutputCable(longLabel))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void addOutputCableAcceptsA255EmojiDescriptionTheHundredthCableAndRejectsTheHundredAndFirst() {
        OutputCable emoji255 = new OutputCable(id(6), "", "😀".repeat(255), OutputLoad.SOCKET,
                outputCable(6, 7).wires());
        assertThat(CableCommands.addOutputCable(emoji255).apply(world).ok()).isTrue();
        List<OutputCable> ninetyNine = IntStream.range(0, 99).mapToObj(i -> outputCable(100 + i, 300 + i)).toList();
        PanelContent c = content(24, List.of(inputCable(1, 2)), ninetyNine, List.of());
        PanelContent hundred = run(c, CableCommands.addOutputCable(outputCable(500, 501)));
        CommandResult.Rejected r = rejected(hundred, CableCommands.addOutputCable(outputCable(600, 601)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("output cables");
    }

    @Test
    void updateOutputCableChangesDescriptionAndMarkAndRejectsLongOnesAndUnknownCables() {
        PanelContent out = run(world, CableCommands.updateOutputCable(id(4), Optional.of("Розетки"), Optional.empty()));
        assertThat(out.outputCables().get(0).description()).isEqualTo("Розетки");
        PanelContent marked = run(world, CableCommands.updateOutputCable(id(4), Optional.empty(), Optional.of("Світло")));
        assertThat(marked.outputCables().get(0).label()).isEqualTo("Світло");
        assertThat(run(world, CableCommands.updateOutputCable(id(4), Optional.of(""), Optional.of("")))).isSameAs(world);
        assertThat(rejection(world, CableCommands.updateOutputCable(id(4), Optional.of("x".repeat(256)), Optional.empty())))
                .isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, CableCommands.updateOutputCable(id(4), Optional.empty(), Optional.of("x".repeat(17)))))
                .isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, CableCommands.updateOutputCable(id(99), Optional.of("x"), Optional.empty())))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void removingAnOutputCableCascadesTheWiresOnItsWires() {
        CommandResult.Applied res = runResult(world, CableCommands.removeOutputCable(id(4)));
        assertThat(res.removedWires()).isEqualTo(1); // W3
        assertThat(wireIds(res.content())).containsExactly(id(30), id(31), id(33));
        assertThat(rejection(world, CableCommands.removeOutputCable(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void anOutputCableBeforeAnotherShiftsTheLaterCableWiresAndTheirWiresAreRerouted() {
        PanelContent two = run(world, CableCommands.addOutputCable(outputCable(6, 7)));
        PanelContent wired = run(two, addAuto(34, term(41, 0), cw(7)));
        CommandResult.Applied res = runResult(wired, CableCommands.removeOutputCable(id(4)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(Terminals.endpointPoint(layout(res.content()), cw(7)).orElseThrow()).isEqualTo(p(250, 4350));
        assertThat(bendsOf(res.content(), 34)).isEqualTo(autoOf(res.content(), 34));
        assertThat(diagonalWires(res.content())).isEmpty();
    }

    // ---- output load ----

    @Test
    void aNewOutputCableLoadsSocketAndSetOutputLoadChangesOnlyTheIcon() {
        PanelContent out = run(world, CableCommands.setOutputLoad(id(4), OutputLoad.LIGHTING));
        assertThat(out.outputCables().get(0).load()).isEqualTo(OutputLoad.LIGHTING);
        assertThat(out.wires()).isSameAs(world.wires());
        assertThat(out.rails()).isSameAs(world.rails());
        assertThat(layout(out).width()).isEqualTo(layout(world).width());
        assertThat(layout(out).height()).isEqualTo(layout(world).height());
        assertThat(layout(out).elements()).isEqualTo(layout(world).elements());
    }

    @Test
    void settingTheSameOutputLoadIsANoOpAndAnUnknownCableIsRejected() {
        assertThat(run(world, CableCommands.setOutputLoad(id(4), OutputLoad.SOCKET))).isSameAs(world);
        assertThat(rejection(world, CableCommands.setOutputLoad(id(99), OutputLoad.LIGHTING))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void settingTheLoadOfAnInputCableIdIsRejected() {
        assertThat(rejection(world, CableCommands.setOutputLoad(id(1), OutputLoad.LIGHTING))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- cable wires ----

    @Test
    void addCableWireAppendsAndExistingWiresKeepTheirPosition() {
        PanelContent out = run(world, CableCommands.addCableWire(id(1), new CableWire(id(8), WireColour.RED)));
        assertThat(out.inputCables().get(0).wires()).extracting(CableWire::id).containsExactly(id(2), id(3), id(8));
        assertThat(out.wires()).isSameAs(world.wires());
    }

    @Test
    void addingAWireToAnEarlierCableShiftsTheLaterCablesAndReroutesTheWiresOnThem() {
        PanelContent two = run(world, CableCommands.addInputCable(cableWithWires(6, 7)));
        PanelContent wired = run(two, addAuto(34, cw(7), in(20, 1)));
        PanelContent out = run(wired, CableCommands.addCableWire(id(1), new CableWire(id(8), WireColour.RED)));
        assertThat(Terminals.endpointPoint(layout(out), cw(7)).orElseThrow()).isEqualTo(p(400, 300)); // was 350
        assertThat(bendsOf(out, 34)).isEqualTo(autoOf(out, 34));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void addCableWireWorksOnOutputCablesToo() {
        PanelContent out = run(world, CableCommands.addCableWire(id(4), new CableWire(id(8), WireColour.BLUE)));
        assertThat(out.outputCables().get(0).wires()).extracting(CableWire::id).containsExactly(id(5), id(8));
    }

    @Test
    void addCableWireRejectsAFifthWireATakenIdAndAnUnknownCable() {
        PanelContent four = run(world, CableCommands.addCableWire(id(1), new CableWire(id(8), WireColour.RED)));
        PanelContent full = run(four, CableCommands.addCableWire(id(1), new CableWire(id(9), WireColour.RED)));
        CommandResult.Rejected r = rejected(full, CableCommands.addCableWire(id(1), new CableWire(id(12), WireColour.RED)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("cable wires");
        assertThat(rejection(world, CableCommands.addCableWire(id(1), new CableWire(id(2), WireColour.RED))))
                .isEqualTo(Rejection.DUPLICATE_ID);
        assertThat(rejection(world, CableCommands.addCableWire(id(99), new CableWire(id(8), WireColour.RED))))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void removingACableWireNothingIsAttachedToDoesNotCascade() {
        CommandResult.Applied res = runResult(world, CableCommands.removeCableWire(id(3)));
        assertThat(res.removedWires()).isZero();
        assertThat(res.content().inputCables().get(0).wires()).extracting(CableWire::id).containsExactly(id(2));
    }

    @Test
    void removingACableWireDeletesThePanelWiresAttachedToIt() {
        CommandResult.Applied res = runResult(world, CableCommands.removeCableWire(id(2)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(wireIds(res.content())).containsExactly(id(31), id(32), id(33));
        assertThat(res.content().inputCables().get(0).wires()).extracting(CableWire::id).containsExactly(id(3));
    }

    @Test
    void removingACableWireShiftsTheRemainingOnesLeftAndReroutesTheirWires() {
        PanelContent withOnBlue = run(world, addAuto(34, cw(3), in(21, 0)));
        CommandResult.Applied res = runResult(withOnBlue, CableCommands.removeCableWire(id(2)));
        assertThat(Terminals.endpointPoint(layout(res.content()), cw(3)).orElseThrow()).isEqualTo(p(100, 300));
        assertThat(bendsOf(res.content(), 34)).isEqualTo(autoOf(res.content(), 34));
        assertThat(diagonalWires(res.content())).isEmpty();
    }

    @Test
    void theLastWireOfAnInputOrOutputCableCannotBeRemoved() {
        assertThat(rejection(world, CableCommands.removeCableWire(id(5)))).isEqualTo(Rejection.LAST_CABLE_WIRE);
        assertThat(rejection(content(), CableCommands.removeCableWire(id(2)))).isEqualTo(Rejection.LAST_CABLE_WIRE);
    }

    @Test
    void removeCableWireRejectsAnUnknownWire() {
        assertThat(rejection(world, CableCommands.removeCableWire(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void setCableWireColourChangesTheColourOnly() {
        PanelContent out = run(world, CableCommands.setCableWireColour(id(3), WireColour.GREEN_YELLOW));
        assertThat(out.inputCables().get(0).wires().get(1)).isEqualTo(new CableWire(id(3), WireColour.GREEN_YELLOW));
        assertThat(out.inputCables().get(0).wires().get(0)).isSameAs(world.inputCables().get(0).wires().get(0));
        assertThat(out.wires()).isSameAs(world.wires());
    }

    @Test
    void settingTheSameCableWireColourIsANoOpAndAnUnknownWireIsRejected() {
        assertThat(run(world, CableCommands.setCableWireColour(id(3), WireColour.BLUE))).isSameAs(world);
        assertThat(rejection(world, CableCommands.setCableWireColour(id(99), WireColour.RED))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- cable sides ----

    static Stream<Arguments> allSidePairs() {
        return java.util.Arrays.stream(CableSide.values())
                .flatMap(i -> java.util.Arrays.stream(CableSide.values()).map(o -> Arguments.of(i, o)));
    }

    @ParameterizedTest(name = "inputs {0}, outputs {1}")
    @MethodSource("allSidePairs")
    void everyCombinationOfSidesIsAcceptedAndStored(CableSide input, CableSide output) {
        PanelContent out = run(world, CableCommands.setCableSides(Optional.of(input), Optional.of(output)));
        assertThat(out.inputCableSide()).isEqualTo(input);
        assertThat(out.outputCableSide()).isEqualTo(output);
        assertThat(PanelValidator.validateContent(out)).isEmpty();
        assertThat(out.rails()).isSameAs(world.rails());
        assertThat(out.inputCables()).isSameAs(world.inputCables());
    }

    @Test
    void changingOneKindLeavesTheOther() {
        PanelContent in = run(world, CableCommands.setInputCableSide(CableSide.LEFT));
        assertThat(in.inputCableSide()).isEqualTo(CableSide.LEFT);
        assertThat(in.outputCableSide()).isEqualTo(CableSide.BOTTOM);
        PanelContent out = run(world, CableCommands.setOutputCableSide(CableSide.RIGHT));
        assertThat(out.inputCableSide()).isEqualTo(CableSide.TOP);
        assertThat(out.outputCableSide()).isEqualTo(CableSide.RIGHT);
    }

    @Test
    void theSameSidesAreANoOpReturningTheSameContent() {
        assertThat(run(world, CableCommands.setCableSides(Optional.empty(), Optional.empty()))).isSameAs(world);
        assertThat(run(world, CableCommands.setCableSides(Optional.of(CableSide.TOP), Optional.of(CableSide.BOTTOM))))
                .isSameAs(world);
    }

    @Test
    void aSideChangeRemovesNoWires() {
        CommandResult.Applied res = runResult(world, CableCommands.setCableSides(Optional.of(CableSide.LEFT),
                Optional.of(CableSide.RIGHT)));
        assertThat(res.removedWires()).isZero();
        assertThat(res.content().wires()).hasSameSizeAs(world.wires());
    }

    @Test
    void wiresOnAMovedCableGetAFreshAutomaticRouteAndDropTheirUserBends() {
        PanelContent edited = run(world, WireCommands.moveBend(id(30), 0, p(300, 900)));
        assertThat(bendsOf(edited, 30)).isNotEqualTo(bendsOf(world, 30));
        PanelContent out = run(edited, CableCommands.setInputCableSide(CableSide.LEFT));
        assertThat(bendsOf(out, 30)).isEqualTo(autoOf(out, 30));
        assertThat(Terminals.endpointPoint(layout(out), cw(2)).orElseThrow()).isEqualTo(p(300, 100));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void wiresOnTheOtherKindAreTranslatedNotReroutedWhenOnlyOneKindMoved() {
        // moving the inputs to the left shifts the rails by (+250, -250)
        PanelContent out = run(world, CableCommands.setInputCableSide(CableSide.LEFT));
        assertThat(bendsOf(out, 31)).isEqualTo(bendsOf(world, 31).stream().map(b -> p(b.x() + 250, b.y() - 250)).toList());
        assertThat(bendsOf(out, 33)).isEqualTo(bendsOf(world, 33).stream().map(b -> p(b.x() + 250, b.y() - 250)).toList());
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void anOutputCableWireIsReroutedWhenTheOutputSideChangesAndInputWiresAreRepaired() {
        PanelContent out = run(world, CableCommands.setOutputCableSide(CableSide.RIGHT));
        assertThat(bendsOf(out, 32)).isEqualTo(autoOf(out, 32));
        assertThat(Terminals.endpointDirection(layout(out), cw(5))).contains(Direction.LEFT);
        assertThat(diagonalWires(out)).isEmpty();
        // the input cable stayed on top: its rails did not move in x, only the bottom band changed
        assertThat(bendsOf(out, 30)).isEqualTo(bendsOf(world, 30));
    }

    @Test
    void whenBothKindsChangeEveryWireStaysAttachedAndOrthogonal() {
        CableSide[][] combos = {{CableSide.RIGHT, CableSide.LEFT}, {CableSide.BOTTOM, CableSide.TOP},
                {CableSide.LEFT, CableSide.LEFT}};
        for (CableSide[] combo : combos) {
            PanelContent out = run(world, CableCommands.setCableSides(Optional.of(combo[0]), Optional.of(combo[1])));
            assertThat(out.wires().stream().map(w -> List.of(w.start(), w.end())).toList())
                    .isEqualTo(world.wires().stream().map(w -> List.of(w.start(), w.end())).toList());
            assertThat(diagonalWires(out)).isEmpty();
            assertThat(PanelValidator.validateContent(out)).isEmpty();
        }
    }

    @Test
    void aWireBetweenTwoCableWiresOfTheMovedKindIsRoutedAgain() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3)), List.of(),
                List.of(), List.of(), List.of(rail(10, 150)), List.of());
        PanelContent wired = run(c, addAuto(30, cw(2), cw(3)));
        PanelContent out = run(wired, CableCommands.setInputCableSide(CableSide.BOTTOM));
        assertThat(bendsOf(out, 30)).isEqualTo(autoOf(out, 30));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void aWireOnAMovedCableWhoseOtherEndDoesNotExistGetsNoBends() {
        PanelContent c = withWires(Edit.withInputCables(content(), List.of(inputCable(1, 2, 3))),
                List.of(wire(30, cw(2), in(99, 0), p(300, 900))));
        PanelContent out = run(c, CableCommands.setInputCableSide(CableSide.LEFT));
        assertThat(out.inputCableSide()).isEqualTo(CableSide.LEFT);
        assertThat(out.wires().get(0).bends()).isEmpty();
    }

    @Test
    void thatSameWireIsKeptWhenOnlyTheOtherKindMoves() {
        PanelContent c = withWires(Edit.withInputCables(content(), List.of(inputCable(1, 2, 3))),
                List.of(wire(30, cw(2), in(99, 0), p(300, 900))));
        PanelContent out = run(c, CableCommands.setOutputCableSide(CableSide.LEFT));
        assertThat(bendsOf(out, 30)).containsExactly(p(300, 900));
    }

    /** The drawing is just under the coordinate range; the rail pushes everything down. */
    private static PanelContent near(CableSide output) {
        PanelContent c = withRails(content(), rail(10, 99_770, dev(20, 0, 2, 2)));
        c = Edit.withOutputCables(c, List.of(outputCable(4, 5)));
        return withSides(c, CableSide.TOP, output);
    }

    @Test
    void aSideChangeThatGrowsTheDrawingBeyondTheCoordinateRangeIsRejected() {
        PanelContent c = near(CableSide.RIGHT);
        assertThat(layout(c).height()).isLessThanOrEqualTo(Limits.MAX_COORD_U);
        CommandResult.Rejected r = rejected(c, CableCommands.setOutputCableSide(CableSide.BOTTOM));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("coordinates");
        // the inputs already stand on top: sharing their row adds no height
        assertThat(CableCommands.setOutputCableSide(CableSide.TOP).apply(c).ok()).isTrue();
    }

    @Test
    void aSideChangeInsideTheCoordinateRangeIsAccepted() {
        PanelContent c = near(CableSide.RIGHT);
        assertThat(CableCommands.setOutputCableSide(CableSide.LEFT).apply(c).ok()).isTrue();
        assertThat(CableCommands.setInputCableSide(CableSide.LEFT).apply(c).ok()).isTrue();
    }

    @Test
    void aRejectedSideChangeLeavesTheContentAsItWas() {
        PanelContent c = near(CableSide.RIGHT);
        assertThat(CableCommands.setOutputCableSide(CableSide.BOTTOM).apply(c)).isInstanceOf(CommandResult.Rejected.class);
        assertThat(c.outputCableSide()).isEqualTo(CableSide.RIGHT);
    }

    @Test
    void addingTheFirstOutputCableAtTheBottomIsRejectedWhenItWouldLeaveTheRange() {
        PanelContent c = withSides(withRails(content(), rail(10, 99_770, dev(20, 0, 2, 2))), CableSide.TOP, CableSide.BOTTOM);
        assertThat(layout(c).height()).isLessThanOrEqualTo(Limits.MAX_COORD_U);
        CommandResult.Rejected r = rejected(c, CableCommands.addOutputCable(outputCable(4, 5)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("coordinates");
    }

    @Test
    void theSameCableOnASideThatTakesNoHeightIsAccepted() {
        PanelContent c = withSides(withRails(content(), rail(10, 99_770, dev(20, 0, 2, 2))), CableSide.TOP, CableSide.RIGHT);
        assertThat(CableCommands.addOutputCable(outputCable(4, 5)).apply(c).ok()).isTrue();
    }

    @Test
    void aNormalPanelAcceptsCablesAndCableWires() {
        assertThat(CableCommands.addOutputCable(outputCable(70, 71)).apply(world).ok()).isTrue();
        assertThat(CableCommands.addCableWire(id(1), new CableWire(id(60), WireColour.RED)).apply(world).ok()).isTrue();
        assertThat(CableCommands.addInputCable(inputCable(6, 7)).apply(world).ok()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(CableSide.class)
    void aWireAddedAfterASideChangeUsesTheNewLayout(CableSide side) {
        PanelContent moved = run(world, CableCommands.setInputCableSide(side));
        PanelContent out = withAuto(moved, 34, cw(3), in(21, 0));
        assertThat(bendsOf(out, 34)).isEqualTo(autoOf(out, 34));
        assertThat(diagonalWires(out)).isEmpty();
        assertThat(wireOf(out, 34).start()).isEqualTo(cw(3));
    }
}
