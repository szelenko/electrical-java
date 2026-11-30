package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.ats;
import static app.electrical.core.editor.EditorFixtures.autoOf;
import static app.electrical.core.editor.EditorFixtures.bendsOf;
import static app.electrical.core.editor.EditorFixtures.busbar;
import static app.electrical.core.editor.EditorFixtures.coil;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.device;
import static app.electrical.core.editor.EditorFixtures.diagonalWires;
import static app.electrical.core.editor.EditorFixtures.feed;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.out;
import static app.electrical.core.editor.EditorFixtures.outputCable;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.withAuto;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.BusbarType;
import app.electrical.core.model.CableSide;
import app.electrical.core.model.DeviceStyle;
import app.electrical.core.model.OutputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Phases;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Layout-changing commands repair the routes of the wires whose terminals moved (no diagonals, ends stay attached). */
class LayoutChangeRepairTest {

    @Test
    void narrowingTheRailWrapsOutputBoxesAndKeepsTheirWiresAttachedAndOrthogonal() {
        List<OutputCable> outputs = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            outputs.add(outputCable(100 + i, 1000 + i * 10, 1001 + i * 10, 1002 + i * 10, 1003 + i * 10));
        }
        PanelContent c = new PanelContent(30, CableSide.LEFT, CableSide.TOP, List.of(inputCable(1, 2)), outputs, List.of(),
                List.of(), List.of(rail(10, 100, dev(20, 0, 2, 2))), List.of());
        c = withAuto(c, 30, cw(1000), in(20, 0));
        c = withAuto(c, 31, cw(1081), in(20, 1));
        assertThat(diagonalWires(c)).isEmpty();
        PanelContent narrow = run(c, RailCommands.setRailWidth(10));
        assertThat(narrow.wires().stream().map(w -> List.of(w.start(), w.end())).toList())
                .isEqualTo(c.wires().stream().map(w -> List.of(w.start(), w.end())).toList());
        assertThat(diagonalWires(narrow)).isEmpty();
        // the wires are automatic routes, so they follow the new layout exactly
        assertThat(bendsOf(narrow, 30)).isEqualTo(autoOf(narrow, 30));
        assertThat(bendsOf(narrow, 31)).isEqualTo(autoOf(narrow, 31));
    }

    @Test
    void addingAnOutputCableThatOpensTheBottomBandShiftsTheLayoutAndKeepsRoutesOrthogonal() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3)), List.of(),
                List.of(), List.of(), List.of(rail(10, 150, dev(20, 0, 2, 2)), rail(11, 100, dev(21, 0, 1, 1))), List.of());
        c = withAuto(c, 30, cw(2), in(20, 0));
        c = withAuto(c, 31, out(20, 1), in(21, 0));
        PanelContent out = run(c, CableCommands.addOutputCable(outputCable(4, 5, 6)));
        assertThat(wireIds(out)).containsExactly(id(30), id(31));
        assertThat(diagonalWires(out)).isEmpty();
    }

    @Test
    void aStyleChangeBetweenCoilAndNonCoilMovesTheTerminalsAndRepairsTheRoutes() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3)), List.of(),
                List.of(), List.of(), List.of(rail(10, 150, device(20, 2, 2, DeviceStyle.CONTACTOR, 2))), List.of());
        c = withAuto(c, 30, cw(2), in(20, 0));
        c = withAuto(c, 31, cw(3), coil(20, 0));
        PanelContent breaker = run(c, ElementCommands.updateElement(id(20), ElementPatch.none().withStyle(DeviceStyle.BREAKER)));
        assertThat(wireIds(breaker)).containsExactly(id(30));
        assertThat(bendsOf(breaker, 30)).isEqualTo(autoOf(breaker, 30));
        assertThat(diagonalWires(breaker)).isEmpty();
        PanelContent back = run(breaker, ElementCommands.updateElement(id(20), ElementPatch.none().withStyle(DeviceStyle.IMPULSE_RELAY)));
        assertThat(bendsOf(back, 30)).isEqualTo(autoOf(back, 30));
        assertThat(diagonalWires(back)).isEmpty();
    }

    @Test
    void anAtsPhasesChangeMovesTheTerminalPointsAndRepairsTheRoutes() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3, 4, 5)), List.of(),
                List.of(), List.of(), List.of(rail(10, 150, ats(20, 2, 4, 1))), List.of());
        c = withAuto(c, 30, cw(2), in(20, 0));
        c = withAuto(c, 31, cw(3), in(20, 1));
        c = withAuto(c, 32, cw(4), in(20, 3));
        PanelContent three = run(c, ElementCommands.updateElement(id(20), ElementPatch.none().withPhases(Phases.THREE)));
        assertThat(wireIds(three)).hasSize(3);
        for (int n = 30; n <= 32; n++) {
            assertThat(bendsOf(three, n)).as("wire %d", n).isEqualTo(autoOf(three, n));
        }
        assertThat(diagonalWires(three)).isEmpty();
    }

    @Test
    void aBusbarTypeChangeThatMovesTheFeedPointsRepairsTheFeedRoutes() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3, 4, 5)), List.of(),
                List.of(), List.of(), List.of(rail(10, 150, List.of(dev(20, 2, 1, 2), dev(21, 3, 1, 2), dev(22, 4, 1, 2)),
                        List.of(busbar(60, BusbarType.LN, 20, 3)))), List.of());
        c = withAuto(c, 30, cw(2), feed(60, 0));
        c = withAuto(c, 31, cw(3), feed(60, 1));
        PanelContent l3n = run(c, BusbarCommands.updateBusbar(id(60), BusbarCommands.BusbarPatch.none().withType(BusbarType.L3N)));
        assertThat(wireIds(l3n)).containsExactly(id(30), id(31));
        assertThat(bendsOf(l3n, 30)).isEqualTo(autoOf(l3n, 30));
        assertThat(bendsOf(l3n, 31)).isEqualTo(autoOf(l3n, 31));
        assertThat(diagonalWires(l3n)).isEmpty();
    }

    @Test
    void aWireWithUserBendsKeepsThemWhenAnUnrelatedRailMoves() {
        PanelContent c = new PanelContent(24, CableSide.TOP, CableSide.BOTTOM, List.of(inputCable(1, 2, 3)), List.of(),
                List.of(), List.of(), List.of(rail(10, 150, dev(20, 0, 2, 2)), rail(11, 100, dev(21, 0, 1, 1))), List.of());
        c = withAuto(c, 30, cw(2), in(20, 0));
        PanelContent edited = run(c, WireCommands.moveBend(id(30), 0, EditorFixtures.p(300, 900)));
        PanelContent moved = run(edited, RailCommands.setRailSpacing(id(11), 2000));
        assertThat(bendsOf(moved, 30)).isEqualTo(bendsOf(edited, 30));
    }
}
