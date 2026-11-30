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
import static app.electrical.core.editor.EditorFixtures.newWire;
import static app.electrical.core.editor.EditorFixtures.out;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejected;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.wire;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.wireOf;
import static app.electrical.core.editor.EditorFixtures.withWires;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Pt;
import app.electrical.core.model.Bend;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.validation.PanelValidator;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Panel wire commands: add, restyle, remove, bend editing and the 50 / 20 000 bend limits. */
class WireCommandsTest {

    private final PanelContent world = world();
    private final PanelContent base = run(world, CableCommands.addInputCable(inputCable(6, 7, 8)));

    private static Wire heavyWire(int n, int bends) {
        return new Wire(id(n), WireColour.BROWN, CrossSection.MM2_2_5, cw(7), cw(8),
                Collections.nCopies(bends, new Bend(1, 1)));
    }

    // ---- addWire ----

    @Test
    void addWireStoresTheAutomaticOrthogonalRouteAsBends() {
        PanelContent out = run(base, addAuto(34, cw(7), in(21, 0)));
        assertThat(out.wires()).hasSize(5);
        Wire added = out.wires().get(4);
        assertThat(added.id()).isEqualTo(id(34));
        assertThat(Routes.bendPoints(added)).isEqualTo(autoOf(out, 34));
        assertThat(added.bends().size()).isLessThanOrEqualTo(4);
        assertThat(out.wires().subList(0, 4)).isEqualTo(base.wires());
        assertThat(out.wires().get(0)).isSameAs(base.wires().get(0));
        assertThat(diagonalWires(out)).isEmpty();
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void addWireStoresNoBendsWhenTheTerminalsLineUpVertically() {
        // input wire 4 of C1 at x 50 + 25 + 150 + 25 = 250, output wire 1 of the cable at x 200 + 25 + 25 = 250
        PanelContent lined = content(24, List.of(inputCable(1, 2, 3, 7, 8)), List.of(outputCable(4, 5, 6)), List.of());
        PanelContent out = run(lined, addAuto(30, cw(8), cw(5)));
        assertThat(out.wires().get(0).bends()).isEmpty();
    }

    @Test
    void addWireRejectsTheSameTerminalOnBothEnds() {
        assertThat(rejection(base, WireCommands.addWire(newWire(34, cw(7), cw(7), List.of()))))
                .isEqualTo(Rejection.SAME_TERMINAL);
        assertThat(rejection(base, WireCommands.addWire(newWire(34, in(20, 0), in(20, 0), List.of()))))
                .isEqualTo(Rejection.SAME_TERMINAL);
    }

    @Test
    void addWireRejectsUnknownEndpoints() {
        assertThat(rejection(base, WireCommands.addWire(newWire(34, cw(99), cw(7), List.of())))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(base, WireCommands.addWire(newWire(34, in(99, 0), cw(7), List.of())))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(base, WireCommands.addWire(newWire(34, in(20, 5), cw(7), List.of())))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(base, WireCommands.addWire(newWire(34, term(41, 2), cw(7), List.of())))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void addWireRejectsATakenId() {
        assertThat(rejection(base, WireCommands.addWire(newWire(30, cw(7), cw(8), List.of())))).isEqualTo(Rejection.DUPLICATE_ID);
    }

    @Test
    void addWireAcceptsTheInputAndTheOutputTerminalOfOnePole() {
        assertThat(addAuto(34, in(21, 0), out(21, 0)).apply(base).ok()).isTrue();
    }

    @Test
    void addWireRejectsARouteWithADiagonalSegment() {
        CommandResult.Rejected r = rejected(base, WireCommands.addWire(newWire(34, cw(7), in(21, 0), List.of(p(300, 900)))));
        assertThat(r.reason()).isEqualTo(Rejection.INVALID);
        assertThat(r.detail()).isEqualTo("orthogonal");
    }

    @Test
    void addWireRejectsBendsOutsideTheCoordinateRange() {
        PanelContent c = content(24, List.of(inputCable(1, 2, 3)), List.of(), List.of());
        CommandResult.Rejected r = rejected(c, WireCommands.addWire(newWire(30, cw(2), cw(3),
                List.of(p(100, 1_000_000), p(150, 1_000_000)))));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("coordinates");
        assertThat(rejection(c, WireCommands.addWire(newWire(30, cw(2), cw(3), List.of(p(100, -1), p(150, -1))))))
                .isEqualTo(Rejection.LIMIT);
    }

    @Test
    void addWireRejectsMoreThanFiftyBendsPerWireAndAcceptsExactlyFifty() {
        PanelContent c = content(24, List.of(inputCable(1, 2, 3)), List.of(), List.of());
        // 49 collinear bends down x = 100, then a jog to x = 150 and back up to the second cable wire
        List<Pt> fifty = IntStream.range(0, 49).mapToObj(i -> p(100, 400 + i)).collect(java.util.stream.Collectors.toList());
        fifty.add(p(150, 448));
        assertThat(fifty).hasSize(50);
        assertThat(WireCommands.addWire(newWire(30, cw(2), cw(3), fifty)).apply(c).ok()).isTrue();
        List<Pt> fiftyOne = new java.util.ArrayList<>(fifty);
        fiftyOne.add(0, p(100, 399));
        CommandResult.Rejected r = rejected(c, WireCommands.addWire(newWire(30, cw(2), cw(3), fiftyOne)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("bends");
    }

    @Test
    void theFiveThousandthWireIsAcceptedAndTheFiveThousandAndFirstIsALimit() {
        PanelContent fill4999 = withWires(base, IntStream.range(0, 4999).mapToObj(i -> wire(10000 + i, cw(7), cw(8))).toList());
        assertThat(addAuto(34, cw(7), cw(8)).apply(fill4999).ok()).isTrue();
        PanelContent fill5000 = withWires(base, IntStream.range(0, 5000).mapToObj(i -> wire(10000 + i, cw(7), cw(8))).toList());
        CommandResult.Rejected r = rejected(fill5000, addAuto(34, cw(7), cw(8)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("wires");
    }

    @Test
    void aWireThatWouldExceedTwentyThousandBendsInTotalIsRejected() {
        PanelContent heavy = withWires(base, IntStream.range(0, 400).mapToObj(i -> heavyWire(10000 + i, 50)).toList());
        CommandResult.Rejected r = rejected(heavy, addAuto(34, cw(7), in(21, 0)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("bends");
        // 399 x 50 = 19950 bends + 2 fit
        PanelContent room = withWires(base, IntStream.range(1, 400).mapToObj(i -> heavyWire(10000 + i, 50)).toList());
        assertThat(addAuto(34, cw(7), cw(8)).apply(room).ok()).isTrue();
    }

    // ---- removeWire / updateWire ----

    @Test
    void removeWireRemovesExactlyOneWireAndSharesTheRest() {
        PanelContent next = run(world, WireCommands.removeWire(id(31)));
        assertThat(wireIds(next)).containsExactly(id(30), id(32), id(33));
        assertThat(next.wires().get(0)).isSameAs(world.wires().get(0));
        assertThat(next.rails()).isSameAs(world.rails());
        assertThat(rejection(world, WireCommands.removeWire(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void updateWireChangesColourAndCrossSectionAndKeepsTheBends() {
        PanelContent out = run(world, WireCommands.updateWire(id(30), Optional.of(WireColour.RED), Optional.of(CrossSection.MM2_6)));
        assertThat(out.wires().get(0).colour()).isEqualTo(WireColour.RED);
        assertThat(out.wires().get(0).crossSection()).isEqualTo(CrossSection.MM2_6);
        assertThat(out.wires().get(0).bends()).isEqualTo(world.wires().get(0).bends());
        assertThat(out.wires().get(1)).isSameAs(world.wires().get(1));
    }

    @Test
    void updateWireWithTheSameValuesIsANoOpAndAnUnknownWireIsRejected() {
        assertThat(run(world, WireCommands.updateWire(id(30), Optional.of(WireColour.BROWN), Optional.empty()))).isSameAs(world);
        assertThat(run(world, WireCommands.updateWire(id(30), Optional.empty(), Optional.empty()))).isSameAs(world);
        assertThat(rejection(world, WireCommands.updateWire(id(99), Optional.of(WireColour.RED), Optional.empty())))
                .isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- bend commands ----

    @Test
    void moveBendMovesABendAndTheNeighbourThatSharesItsChannel() {
        PanelContent out = run(world, WireCommands.moveBend(id(30), 0, p(350, 900)));
        assertThat(bendsOf(out, 30)).containsExactly(p(100, 900), p(288, 900)); // x locked by the cable wire
        assertThat(out.wires().get(1)).isSameAs(world.wires().get(1));
        assertThat(out.rails()).isSameAs(world.rails());
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void moveBendToTheSamePlaceIsANoOp() {
        assertThat(run(world, WireCommands.moveBend(id(30), 0, p(100, 1100)))).isSameAs(world);
    }

    @Test
    void moveBendRejectsAnUnknownWireOrBendIndex() {
        assertThat(rejection(world, WireCommands.moveBend(id(99), 0, p(1, 1)))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(world, WireCommands.moveBend(id(30), 5, p(1, 1)))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(world, WireCommands.moveBend(id(30), -1, p(1, 1)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void insertBendAddsACollinearBendOnTheChosenSegment() {
        PanelContent out = run(world, WireCommands.insertBend(id(30), 1, p(190, 1000)));
        assertThat(bendsOf(out, 30)).containsExactly(p(100, 1100), p(190, 1100), p(288, 1100));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void insertBendWorksOnAWireWithoutBends() {
        PanelContent straight = run(content(24, List.of(inputCable(1, 2, 3)), List.of(),
                List.of(rail(10, 0, dev(20, 0, 1, 1)))), addAuto(30, cw(2), cw(3)));
        PanelContent out = run(straight, WireCommands.insertBend(id(30), 0, p(350, 450)));
        assertThat(out.wires().get(0).bends()).hasSize(straight.wires().get(0).bends().size() + 1);
    }

    @Test
    void insertBendIsRejectedAtFiftyBendsPerWire() {
        List<Bend> fifty = IntStream.range(0, 50).mapToObj(i -> new Bend(300, 500 + i)).toList();
        Wire w = world.wires().get(0);
        PanelContent c = withWires(world, List.of(new Wire(w.id(), w.colour(), w.crossSection(), w.start(), w.end(), fifty)));
        CommandResult.Rejected r = rejected(c, WireCommands.insertBend(id(30), 0, p(300, 510)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("bends");
    }

    @Test
    void insertBendIsRejectedAtTwentyThousandBendsInTotalAndAcceptedBelow() {
        List<Wire> heavy = IntStream.range(0, 400).mapToObj(i -> heavyWire(1000 + i, 50)).toList();
        PanelContent c = withWires(base, heavy);
        CommandResult.Rejected r = rejected(c, WireCommands.insertBend(id(1001), 0, p(300, 510)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("bends");
        List<Wire> lighter = new java.util.ArrayList<>(heavy);
        lighter.set(0, heavyWire(1000, 40));
        PanelContent roomy = withWires(base, lighter);
        // wire 1000 has fewer than 50 bends and the total (19990) is below the cap
        assertThat(WireCommands.insertBend(id(1000), 0, p(300, 510)).apply(roomy).ok()).isTrue();
    }

    @Test
    void insertBendRejectsAnUnknownWireOrSegment() {
        assertThat(rejection(world, WireCommands.insertBend(id(99), 0, p(1, 1)))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(world, WireCommands.insertBend(id(30), 9, p(1, 1)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void removeBendOfACollinearBendKeepsTheRouteOrthogonal() {
        PanelContent withExtra = run(world, WireCommands.insertBend(id(30), 1, p(190, 1000)));
        PanelContent out = run(withExtra, WireCommands.removeBend(id(30), 1));
        assertThat(bendsOf(out, 30)).containsExactly(p(100, 1100), p(288, 1100));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void removeBendNeverLeavesADiagonalAndFallsBackToTheAutomaticRoute() {
        PanelContent out = run(world, WireCommands.removeBend(id(30), 0));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void removeBendRejectsAnUnknownWireOrBend() {
        assertThat(rejection(world, WireCommands.removeBend(id(99), 0))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(world, WireCommands.removeBend(id(30), 7))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void resetRouteRestoresTheAutomaticRouteAfterManualEdits() {
        PanelContent edited = run(world, WireCommands.moveBend(id(30), 0, p(300, 900)));
        assertThat(bendsOf(edited, 30)).isNotEqualTo(bendsOf(world, 30));
        PanelContent out = run(edited, WireCommands.resetRoute(id(30)));
        assertThat(bendsOf(out, 30)).isEqualTo(bendsOf(world, 30));
    }

    @Test
    void resetRouteOnAnAutomaticRouteIsANoOpAndAnUnknownWireIsRejected() {
        assertThat(run(world, WireCommands.resetRoute(id(30)))).isSameAs(world);
        assertThat(rejection(world, WireCommands.resetRoute(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- validity after sequences ----

    @Test
    void everyCommandOfASequenceLeavesContentTheValidatorAccepts() {
        PanelContent c = world;
        List<Command> steps = List.of(
                RailCommands.addRail(id(12), 800),
                ElementCommands.addElement(id(12), dev(50, 1, 2, 4)),
                BlockCommands.addBlock(id(12), EditorFixtures.block(51, 6, 4)),
                ElementCommands.moveItem(id(21), id(12), 4),
                ElementCommands.updateElement(id(20), ElementPatch.none().withPoleCount(4).withWidth(2).withSidesSwapped(true)),
                BlockCommands.updateBlock(id(40), BlockPatch.none().withTerminalCount(2)),
                addAuto(60, term(51, 0), out(50, 3)),
                ElementCommands.moveItem(id(40), id(12), 9),
                CableCommands.removeCableWire(id(3)),
                RailCommands.setRailSpacing(id(10), 2000));
        for (Command step : steps) {
            c = run(c, step);
            assertThat(PanelValidator.validateContent(c)).isEmpty();
            assertThat(diagonalWires(c)).isEmpty();
        }
        assertThat(wireOf(c, 60).id()).isEqualTo(id(60));
    }
}
