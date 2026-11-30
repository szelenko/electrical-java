package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.autoOf;
import static app.electrical.core.editor.EditorFixtures.bendsOf;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.diagonalWires;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejected;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.runResult;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.withRows;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.editor.EditorFixtures.rowBlock;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Pt;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Rail commands: add, remove with cascade, spacing, panel-wide rail width; the shared "world" fixture. */
class RailCommandsTest {

    private final PanelContent world = world();

    @Test
    void worldFixtureHasTheHandComputedAutoRoutesAndIsOrthogonal() {
        assertThat(bendsOf(world, 30)).containsExactly(p(100, 1100), p(288, 1100));
        // rail-block contacts leave horizontally: the route takes a vertical channel left of the block
        assertThat(bendsOf(world, 33)).containsExactly(p(125, 3013), p(125, 1800), p(988, 1800));
        assertThat(diagonalWires(world)).isEmpty();
    }

    @Test
    void addRailAppendsAnEmptyRailWithTheDefaultSpacing() {
        CommandResult.Applied out = runResult(world, RailCommands.addRail(id(12)));
        assertThat(out.removedWires()).isZero();
        assertThat(out.content().rails().get(2)).isEqualTo(new Rail(id(12), 1500, List.of(), List.of(), List.of()));
    }

    @Test
    void addRailKeepsEveryUntouchedSubtreeAndWireIdentity() {
        PanelContent next = run(world, RailCommands.addRail(id(12)));
        assertThat(next.inputCables()).isSameAs(world.inputCables());
        assertThat(next.outputCables()).isSameAs(world.outputCables());
        assertThat(next.rails().get(0)).isSameAs(world.rails().get(0));
        assertThat(next.rails().get(1)).isSameAs(world.rails().get(1));
        assertThat(next.wires().get(0)).isSameAs(world.wires().get(0));
        // W3 ends on the output cable that moved down, but the channel (above the higher stub) is unchanged
        assertThat(next.wires().get(2)).isSameAs(world.wires().get(2));
        assertThat(bendsOf(next, 32)).isEqualTo(autoOf(next, 32));
        assertThat(diagonalWires(next)).isEmpty();
    }

    @Test
    void addRailAcceptsCustomAndZeroSpacing() {
        assertThat(run(world, RailCommands.addRail(id(12), 999)).rails()).hasSize(3);
        assertThat(run(world, RailCommands.addRail(id(12), 0)).rails()).hasSize(3);
    }

    @Test
    void addRailRejectsNegativeSpacingAndSpacingAboveTheLimit() {
        assertThat(rejection(world, RailCommands.addRail(id(12), -1))).isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, RailCommands.addRail(id(12), 1_000_000))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void addRailRejectsATakenId() {
        assertThat(rejection(world, RailCommands.addRail(id(1)))).isEqualTo(Rejection.DUPLICATE_ID); // a cable
        assertThat(rejection(world, RailCommands.addRail(id(10)))).isEqualTo(Rejection.DUPLICATE_ID); // a rail
    }

    @Test
    void addRailAcceptsTheEighthRailAndRejectsTheNinth() {
        List<Rail> seven = IntStream.range(0, 7).mapToObj(i -> rail(10 + i, 150)).toList();
        PanelContent c = withRails(content(), seven.toArray(Rail[]::new));
        PanelContent eight = run(c, RailCommands.addRail(id(99)));
        assertThat(eight.rails()).hasSize(8);
        CommandResult.Rejected rejected = rejected(eight, RailCommands.addRail(id(98)));
        assertThat(rejected.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(rejected.detail()).isEqualTo("rails");
    }

    @Test
    void addRailRejectsASpacingThatPushesTheDrawingOutOfTheCoordinateRange() {
        PanelContent c = withRails(content(), rail(10, 99_000));
        CommandResult.Rejected rejected = rejected(c, RailCommands.addRail(id(11), 900_000));
        assertThat(rejected.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(rejected.detail()).isEqualTo("coordinates");
    }

    @Test
    void removeRailCascadesItsItemsAndWiresAndReportsTheCount() {
        CommandResult.Applied out = runResult(world, RailCommands.removeRail(id(11)));
        assertThat(out.removedWires()).isEqualTo(1); // W4 on B2
        assertThat(out.content().rails()).extracting(Rail::id).containsExactly(id(10));
        assertThat(wireIds(out.content())).containsExactly(id(30), id(31), id(32));
        assertThat(out.content().rails().get(0)).isSameAs(world.rails().get(0));
        assertThat(bendsOf(out.content(), 32)).isEqualTo(autoOf(out.content(), 32)); // output row moved up
        assertThat(diagonalWires(out.content())).isEmpty();
        assertThat(PanelValidator.validateContent(out.content())).isEmpty();
    }

    @Test
    void removingTheFirstRailDeletesItsElementsBlocksAndEveryWireOnThem() {
        CommandResult.Applied out = runResult(world, RailCommands.removeRail(id(10)));
        assertThat(out.removedWires()).isEqualTo(4);
        assertThat(out.content().wires()).isEmpty();
        assertThat(out.content().rails()).extracting(Rail::id).containsExactly(id(11));
    }

    @Test
    void removingAnEmptyRailRemovesNoWire() {
        PanelContent withEmpty = run(world, RailCommands.addRail(id(12)));
        assertThat(runResult(withEmpty, RailCommands.removeRail(id(12))).removedWires()).isZero();
    }

    @Test
    void removeRailRejectsAnUnknownRail() {
        assertThat(rejection(world, RailCommands.removeRail(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void spacingChangeTranslatesWiresWhoseBothEndsMoveTogetherAndReroutesTheOthers() {
        PanelContent spaced = run(world, RailCommands.setRailSpacing(id(10), 1600));
        assertThat(spaced.rails().get(0).spacingTenths()).isEqualTo(1600);
        // W2 (E1.out -> B1.t2): both on R1 -> rigid translation by +100 u
        assertThat(bendsOf(spaced, 31)).isEqualTo(bendsOf(world, 31).stream().map(b -> p(b.x(), b.y() + 100)).toList());
        // W4 (B2 on R2, E2 on R1): both shift by +100 -> rigid translation
        assertThat(bendsOf(spaced, 33)).isEqualTo(bendsOf(world, 33).stream().map(b -> p(b.x(), b.y() + 100)).toList());
        // W1 (cable wire fixed, E1 moves) is an untouched auto route -> re-routed
        assertThat(bendsOf(spaced, 30)).isEqualTo(autoOf(spaced, 30));
        assertThat(diagonalWires(spaced)).isEmpty();
    }

    @Test
    void spacingChangeLeavesOtherRailsAndCablesShared() {
        PanelContent spaced = run(world, RailCommands.setRailSpacing(id(10), 1600));
        assertThat(spaced.rails().get(1)).isSameAs(world.rails().get(1));
        assertThat(spaced.rails().get(0).elements()).isSameAs(world.rails().get(0).elements());
        assertThat(spaced.inputCables()).isSameAs(world.inputCables());
    }

    @Test
    void spacingChangeRejectsNegativeAndTooLargeValues() {
        assertThat(rejection(world, RailCommands.setRailSpacing(id(10), -10))).isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, RailCommands.setRailSpacing(id(10), 1_000_000))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void spacingChangeRejectsAnUnknownRail() {
        assertThat(rejection(world, RailCommands.setRailSpacing(id(99), 100))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void settingTheSameSpacingIsANoOpReturningTheSameContent() {
        assertThat(run(world, RailCommands.setRailSpacing(id(10), 1500))).isSameAs(world);
    }

    @Test
    void railWidthShrinksAndGrowsDownToTheRightmostItemEnd() {
        assertThat(run(world, RailCommands.setRailWidth(10)).railWidthModules()).isEqualTo(10);
        assertThat(run(world, RailCommands.setRailWidth(60)).railWidthModules()).isEqualTo(60);
    }

    @Test
    void railWidthBelowTheRightmostItemEndIsRejected() {
        assertThat(rejection(world, RailCommands.setRailWidth(8))).isEqualTo(Rejection.RAIL_TOO_NARROW);
    }

    @Test
    void railWidthOutsideOneToSixtyIsRejected() {
        assertThat(rejection(world, RailCommands.setRailWidth(0))).isEqualTo(Rejection.INVALID_SIZE);
        assertThat(rejection(world, RailCommands.setRailWidth(61))).isEqualTo(Rejection.INVALID_SIZE);
        assertThat(rejection(world, RailCommands.setRailWidth(-2))).isEqualTo(Rejection.INVALID_SIZE);
    }

    @Test
    void railWidthBelowARowBlockEndIsRejectedForBothRows() {
        PanelContent top = withRows(content(), List.of(rowBlock(50, 4, 2)), List.of());
        PanelContent bottom = withRows(content(), List.of(), List.of(rowBlock(50, 4, 2)));
        for (PanelContent c : List.of(top, bottom)) {
            assertThat(run(c, RailCommands.setRailWidth(5)).railWidthModules()).isEqualTo(5);
            assertThat(rejection(c, RailCommands.setRailWidth(4))).isEqualTo(Rejection.ROW_OVERFLOW);
        }
    }

    @Test
    void railWidthReportsARailItemBeforeARowOverflow() {
        PanelContent c = withRows(withRails(content(), rail(10, 150, dev(20, 0, 2, 2))),
                List.of(rowBlock(50, 0, 2)), List.of());
        assertThat(rejection(c, RailCommands.setRailWidth(1))).isEqualTo(Rejection.RAIL_TOO_NARROW);
    }

    @Test
    void railWidthDoesNotTouchWires() {
        assertThat(run(world, RailCommands.setRailWidth(30)).wires()).isSameAs(world.wires());
    }

    @Test
    void railWidthIsOneValueForEveryRailSoALaterRailUsesIt() {
        PanelContent narrow = run(withRails(content(), rail(9, 150)), RailCommands.setRailWidth(10));
        narrow = run(narrow, RailCommands.addRail(id(10)));
        assertThat(rejection(narrow, ElementCommands.addElement(id(10), dev(20, 9, 2, 2))))
                .isEqualTo(Rejection.OUT_OF_RAIL);
        PanelContent wider = run(narrow, RailCommands.setRailWidth(30));
        assertThat(ElementCommands.addElement(id(10), dev(20, 9, 2, 2)).apply(wider).ok()).isTrue();
    }
}
