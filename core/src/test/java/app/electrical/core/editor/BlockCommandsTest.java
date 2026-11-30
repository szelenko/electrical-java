package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.block;
import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.cw;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.diagonalWires;
import static app.electrical.core.editor.EditorFixtures.in;
import static app.electrical.core.editor.EditorFixtures.inputCable;
import static app.electrical.core.editor.EditorFixtures.layout;
import static app.electrical.core.editor.EditorFixtures.p;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.rejected;
import static app.electrical.core.editor.EditorFixtures.rejection;
import static app.electrical.core.editor.EditorFixtures.rowBlock;
import static app.electrical.core.editor.EditorFixtures.run;
import static app.electrical.core.editor.EditorFixtures.runResult;
import static app.electrical.core.editor.EditorFixtures.term;
import static app.electrical.core.editor.EditorFixtures.wireIds;
import static app.electrical.core.editor.EditorFixtures.withAuto;
import static app.electrical.core.editor.EditorFixtures.withRows;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.ContactSide;
import app.electrical.core.model.ItemColour;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Row;
import app.electrical.core.model.TerminalBlock;
import app.electrical.core.validation.PanelValidator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Terminal block commands on rails and in the two terminal rows. */
class BlockCommandsTest {

    private final PanelContent world = world();

    private static List<String> rowIds(PanelContent c, Row row) {
        return c.row(row).stream().map(TerminalBlock::id).toList();
    }

    private static Row other(Row row) {
        return row == Row.TOP ? Row.BOTTOM : Row.TOP;
    }

    /** 24 modules; top row: id50 [0,2) 3 contacts, id51 [6,7); bottom row: id52 [3,4), id53 [10,12) 4 contacts. */
    private static PanelContent rows() {
        PanelContent c = content(24, List.of(inputCable(1, 2, 3)), List.of(),
                List.of(rail(10, 150, List.of(dev(20, 0, 2, 2)), List.of(block(40, 8, 2)), List.of())));
        return withRows(c, List.of(rowBlock(50, 0, 3), rowBlock(51, 6, 2)),
                List.of(rowBlock(52, 3, 2), rowBlock(53, 10, 4)));
    }

    // ---- rail blocks: addBlock ----

    @Test
    void addBlockInsertsOrderedByOffsetAndSharesTheRest() {
        PanelContent next = run(world, BlockCommands.addBlock(id(11), block(42, 2, 2)));
        assertThat(next.rails().get(1).terminalBlocks()).extracting(TerminalBlock::id).containsExactly(id(41), id(42));
        assertThat(next.rails().get(0)).isSameAs(world.rails().get(0));
        PanelContent ordered = run(next, BlockCommands.addBlock(id(11), block(43, 1, 1)));
        assertThat(ordered.rails().get(1).terminalBlocks()).extracting(TerminalBlock::id)
                .containsExactly(id(41), id(43), id(42));
    }

    @Test
    void addBlockAcceptsUpToTwelveContactsAColourAndALabel() {
        assertThat(BlockCommands.addBlock(id(11), block(42, 2, 12)).apply(world).ok()).isTrue();
        TerminalBlock coloured = new TerminalBlock(id(42), 2, 1, 2, ItemColour.BLUE, "N");
        assertThat(BlockCommands.addBlock(id(11), coloured).apply(world).ok()).isTrue();
    }

    @Test
    void addBlockRejectsThirteenContactsOnARailBlock() {
        CommandResult.Rejected r = rejected(world, BlockCommands.addBlock(id(11), block(42, 2, 13)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("rail terminals");
    }

    @Test
    void addBlockRejectsZeroContactsAndAWidthOtherThanOne() {
        assertThat(rejection(world, BlockCommands.addBlock(id(11), block(42, 2, 0)))).isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, BlockCommands.addBlock(id(11), new TerminalBlock(id(42), 2, 2, 2,
                ItemColour.DEFAULT, "")))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void addBlockRejectsALabelOverSixteenCodePoints() {
        TerminalBlock b = new TerminalBlock(id(42), 2, 1, 2, ItemColour.DEFAULT, "x".repeat(17));
        assertThat(rejection(world, BlockCommands.addBlock(id(11), b))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void addBlockRejectsOverlapPastTheEndNegativeOffsetDuplicateIdAndUnknownRail() {
        assertThat(rejection(world, BlockCommands.addBlock(id(11), block(42, 0, 1)))).isEqualTo(Rejection.OVERLAP);
        assertThat(rejection(world, BlockCommands.addBlock(id(11), block(42, 24, 1)))).isEqualTo(Rejection.OUT_OF_RAIL);
        assertThat(rejection(world, BlockCommands.addBlock(id(11), block(42, -1, 1))))
                .isEqualTo(Rejection.NEGATIVE_OFFSET);
        assertThat(rejection(world, BlockCommands.addBlock(id(11), block(41, 5, 1)))).isEqualTo(Rejection.DUPLICATE_ID);
        assertThat(rejection(world, BlockCommands.addBlock(id(99), block(42, 5, 1)))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- rail blocks: updateBlock ----

    @Test
    void removingContactsDeletesOnlyTheWiresOnTheRemovedOnes() {
        CommandResult.Applied res = runResult(world, BlockCommands.updateBlock(id(40), BlockPatch.none().withTerminalCount(1)));
        assertThat(res.removedWires()).isEqualTo(1); // W2 on contact 2; W3 on contact 0 stays
        assertThat(wireIds(res.content())).containsExactly(id(30), id(32), id(33));
        // rail-block contacts keep their place when the count changes: W3 is untouched
        assertThat(EditorFixtures.wireOf(res.content(), 32)).isSameAs(EditorFixtures.wireOf(world, 32));
        assertThat(Terminals.endpointPoint(layout(res.content()), term(40, 0)).orElseThrow()).isEqualTo(p(1625, 1938));
        assertThat(diagonalWires(res.content())).isEmpty();
    }

    @Test
    void growingABlockAddsContactsWithoutRemovingWires() {
        CommandResult.Applied res = runResult(world, BlockCommands.updateBlock(id(40), BlockPatch.none().withTerminalCount(4)));
        assertThat(res.removedWires()).isZero();
        assertThat(res.content().rails().get(0).terminalBlocks().get(0).terminalCount()).isEqualTo(4);
    }

    @Test
    void updateBlockRejectsTooManyZeroContactsAndAnOverlongLabel() {
        CommandResult.Rejected tooMany = rejected(world, BlockCommands.updateBlock(id(40), BlockPatch.none().withTerminalCount(13)));
        assertThat(tooMany.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(rejection(world, BlockCommands.updateBlock(id(40), BlockPatch.none().withTerminalCount(0))))
                .isEqualTo(Rejection.INVALID);
        assertThat(rejection(world, BlockCommands.updateBlock(id(40), BlockPatch.none().withLabel("x".repeat(17)))))
                .isEqualTo(Rejection.INVALID);
    }

    @Test
    void colourAndLabelChangeWithoutTouchingWiresAndColourCanBeCleared() {
        PanelContent out = run(world, BlockCommands.updateBlock(id(40),
                BlockPatch.none().withColour(ItemColour.BLUE).withLabel("N")));
        TerminalBlock b = out.rails().get(0).terminalBlocks().get(0);
        assertThat(b.colour()).isEqualTo(ItemColour.BLUE);
        assertThat(b.label()).isEqualTo("N");
        assertThat(out.wires()).isSameAs(world.wires());
        PanelContent cleared = run(out, BlockCommands.updateBlock(id(40), BlockPatch.none().withColour(ItemColour.DEFAULT)));
        assertThat(cleared.rails().get(0).terminalBlocks().get(0).colour()).isEqualTo(ItemColour.DEFAULT);
    }

    @Test
    void anUnchangedBlockPatchReturnsTheSameContent() {
        assertThat(run(world, BlockCommands.updateBlock(id(40), BlockPatch.none().withTerminalCount(3)))).isSameAs(world);
        assertThat(run(world, BlockCommands.updateBlock(id(40), BlockPatch.none()))).isSameAs(world);
    }

    @Test
    void updateBlockRejectsAnUnknownBlock() {
        assertThat(rejection(world, BlockCommands.updateBlock(id(99), BlockPatch.none()))).isEqualTo(Rejection.NOT_FOUND);
    }

    // ---- removeBlock ----

    @Test
    void removingABlockDeletesAllWiresOnAnyContact() {
        CommandResult.Applied res = runResult(world, BlockCommands.removeBlock(id(40)));
        assertThat(res.removedWires()).isEqualTo(2);
        assertThat(wireIds(res.content())).containsExactly(id(30), id(33));
        assertThat(res.content().rails().get(0).terminalBlocks()).isEmpty();
    }

    @Test
    void removeBlockRejectsAnUnknownBlock() {
        assertThat(rejection(world, BlockCommands.removeBlock(id(99)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void removingARowBlockDeletesItWithItsWiresInOneCommand(Row row) {
        int blockId = row == Row.TOP ? 50 : 52;
        PanelContent c = withAuto(rows(), 30, term(blockId, 0, ContactSide.TOP), cw(2));
        CommandResult.Applied res = runResult(c, BlockCommands.removeBlock(id(blockId)));
        assertThat(res.removedWires()).isEqualTo(1);
        assertThat(rowIds(res.content(), row)).doesNotContain(id(blockId));
        assertThat(res.content().wires()).isEmpty();
    }

    // ---- row blocks: addRowBlock ----

    @ParameterizedTest
    @EnumSource(Row.class)
    void addRowBlockAddsToThatRowOnlyOrderedByOffset(Row row) {
        PanelContent c = rows();
        PanelContent out = run(c, BlockCommands.addRowBlock(row, rowBlock(60, 4, 2)));
        assertThat(rowIds(out, row)).isEqualTo(row == Row.TOP ? List.of(id(50), id(60), id(51))
                : List.of(id(52), id(60), id(53)));
        assertThat(out.row(other(row))).isSameAs(c.row(other(row)));
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void theSameOffsetInTheOtherRowIsFree() {
        assertThat(BlockCommands.addRowBlock(Row.BOTTOM, rowBlock(60, 0, 3)).apply(rows()).ok()).isTrue();
        assertThat(BlockCommands.addRowBlock(Row.TOP, rowBlock(60, 3, 2)).apply(rows()).ok()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void addRowBlockRejectsAnOverlapInThatRow(Row row) {
        int taken = row == Row.TOP ? 1 : 3;
        assertThat(rejection(rows(), BlockCommands.addRowBlock(row, rowBlock(60, taken, 2)))).isEqualTo(Rejection.OVERLAP);
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void addRowBlockRejectsABlockPastTheRailWidthAndAcceptsOneEndingAtIt(Row row) {
        assertThat(rejection(rows(), BlockCommands.addRowBlock(row, rowBlock(60, 23, 4)))).isEqualTo(Rejection.OUT_OF_ROW);
        assertThat(BlockCommands.addRowBlock(row, rowBlock(60, 22, 4)).apply(rows()).ok()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void addRowBlockRejectsANegativeOffsetAndAWrongWidth(Row row) {
        assertThat(rejection(rows(), BlockCommands.addRowBlock(row, rowBlock(60, -1, 2))))
                .isEqualTo(Rejection.NEGATIVE_OFFSET);
        TerminalBlock wrong = new TerminalBlock(id(60), 12, 1, 4, ItemColour.DEFAULT, "");
        assertThat(rejection(rows(), BlockCommands.addRowBlock(row, wrong))).isEqualTo(Rejection.INVALID);
    }

    @Test
    void addRowBlockRejectsAnIdUsedInTheOtherRowOnARailOrAsACable() {
        assertThat(rejection(rows(), BlockCommands.addRowBlock(Row.BOTTOM, rowBlock(50, 20, 2))))
                .isEqualTo(Rejection.DUPLICATE_ID);
        assertThat(rejection(rows(), BlockCommands.addRowBlock(Row.TOP, rowBlock(52, 20, 2))))
                .isEqualTo(Rejection.DUPLICATE_ID);
        assertThat(rejection(rows(), BlockCommands.addRowBlock(Row.TOP, rowBlock(40, 20, 2))))
                .isEqualTo(Rejection.DUPLICATE_ID);
        assertThat(rejection(rows(), BlockCommands.addRowBlock(Row.BOTTOM, rowBlock(2, 20, 2))))
                .isEqualTo(Rejection.DUPLICATE_ID);
    }

    private static PanelContent fullRow(Row row, int railWidth) {
        List<TerminalBlock> blocks = IntStream.range(0, Limits.MAX_ROW_BLOCKS)
                .mapToObj(i -> rowBlock(100 + i, i, 1)).toList();
        PanelContent c = new PanelContent(railWidth, app.electrical.core.model.CableSide.TOP,
                app.electrical.core.model.CableSide.BOTTOM, List.of(inputCable(1, 2)), List.of(), List.of(), List.of(),
                List.of(), List.of());
        return row == Row.TOP ? withRows(c, blocks, List.of()) : withRows(c, List.of(), blocks);
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void theSixtyFirstBlockOfARowIsALimitButAFullRowDoesNotBlockTheOther(Row row) {
        PanelContent full = fullRow(row, 60);
        CommandResult.Rejected r = rejected(full, BlockCommands.addRowBlock(row, rowBlock(999, 0, 1)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("row blocks");
        assertThat(BlockCommands.addRowBlock(other(row), rowBlock(999, 0, 1)).apply(full).ok()).isTrue();
    }

    @Test
    void addRowBlockRejectsMoreThanSixtyContacts() {
        TerminalBlock tooMany = new TerminalBlock(id(60), 0, 31, 61, ItemColour.DEFAULT, "");
        CommandResult.Rejected r = rejected(withWidthSixty(), BlockCommands.addRowBlock(Row.TOP, tooMany));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("row terminals");
    }

    private static PanelContent withWidthSixty() {
        return EditorFixtures.withWidth(content(), 60);
    }

    // ---- moveRowBlock within a row ----

    @ParameterizedTest
    @EnumSource(Row.class)
    void movingARowBlockWithinItsRowKeepsItsWiresAttached(Row row) {
        int blockId = row == Row.TOP ? 50 : 52;
        PanelContent c = withAuto(rows(), 30, term(blockId, 0, ContactSide.TOP), in(20, 0));
        PanelContent out = run(c, BlockCommands.moveRowBlock(id(blockId), 15));
        assertThat(out.row(row).stream().filter(b -> b.id().equals(id(blockId))).findFirst().orElseThrow()
                .offsetModules()).isEqualTo(15);
        assertThat(out.wires()).hasSize(1);
        int x = Terminals.endpointPoint(layout(out), term(blockId, 0, ContactSide.TOP)).orElseThrow().x();
        assertThat(x).isGreaterThan(200 + 15 * 175);
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void movingToTheSameOffsetChangesNothing() {
        PanelContent c = rows();
        assertThat(run(c, BlockCommands.moveRowBlock(id(50), 0))).isSameAs(c);
        assertThat(run(c, BlockCommands.moveRowBlock(id(52), 3, Row.BOTTOM))).isSameAs(c);
    }

    @Test
    void aBlockJumpingOverAnotherKeepsTheRowOrdered() {
        PanelContent out = run(rows(), BlockCommands.moveRowBlock(id(50), 10));
        assertThat(rowIds(out, Row.TOP)).containsExactly(id(51), id(50));
    }

    static Stream<Arguments> rowMoveRejections() {
        return Stream.of(
                Arguments.of("onto a neighbour (top)", 50, 5, Rejection.OVERLAP),
                Arguments.of("onto a neighbour (bottom)", 52, 10, Rejection.OVERLAP),
                Arguments.of("past the row end", 51, 24, Rejection.OUT_OF_ROW),
                Arguments.of("to a negative offset", 53, -1, Rejection.NEGATIVE_OFFSET),
                Arguments.of("an unknown block", 99, 1, Rejection.NOT_FOUND),
                Arguments.of("a rail block", 40, 1, Rejection.NOT_FOUND));
    }

    @ParameterizedTest(name = "moveRowBlock rejects moving {0}")
    @MethodSource("rowMoveRejections")
    void moveRowBlockRejects(String name, int blockId, int offset, Rejection reason) {
        assertThat(rejection(rows(), BlockCommands.moveRowBlock(id(blockId), offset))).isEqualTo(reason);
    }

    // ---- moveRowBlock between rows ----

    static Stream<Arguments> betweenRows() {
        return Stream.of(Arguments.of(Row.TOP, Row.BOTTOM, 50, 5), Arguments.of(Row.BOTTOM, Row.TOP, 53, 14));
    }

    @ParameterizedTest(name = "{0} to {1}")
    @MethodSource("betweenRows")
    void dragBetweenRowsLandsAtTheDropOffsetWithIdAndSettings(Row from, Row to, int blockId, int offset) {
        PanelContent c = rows();
        TerminalBlock before = c.row(from).stream().filter(b -> b.id().equals(id(blockId))).findFirst().orElseThrow();
        PanelContent out = run(c, BlockCommands.moveRowBlock(id(blockId), offset, to));
        assertThat(rowIds(out, from)).doesNotContain(id(blockId));
        TerminalBlock moved = out.row(to).stream().filter(b -> b.id().equals(id(blockId))).findFirst().orElseThrow();
        assertThat(moved).isEqualTo(new TerminalBlock(before.id(), offset, before.widthModules(),
                before.terminalCount(), before.colour(), before.label()));
        assertThat(BlockCommands.rowOfBlock(out, id(blockId))).contains(to);
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void movingBetweenRowsKeepsTheWiresAttachedWithTheirContactSideAndOrthogonal() {
        PanelContent c = withAuto(rows(), 30, term(50, 1, ContactSide.BOTTOM), in(20, 0));
        c = withAuto(c, 31, term(50, 0, ContactSide.TOP), cw(2));
        PanelContent out = run(c, BlockCommands.moveRowBlock(id(50), 5, Row.BOTTOM));
        assertThat(out.wires().stream().map(w -> List.of(w.id(), w.start(), w.end())).toList())
                .isEqualTo(c.wires().stream().map(w -> List.of(w.id(), w.start(), w.end())).toList());
        assertThat(diagonalWires(out)).isEmpty();
        assertThat(Terminals.endpointPoint(layout(out), term(50, 0, ContactSide.TOP)).orElseThrow().y())
                .isEqualTo(layout(out).bottomRowY());
    }

    @Test
    void aDropOnATakenPlaceOfTheOtherRowIsAnOverlap() {
        assertThat(rejection(rows(), BlockCommands.moveRowBlock(id(50), 3, Row.BOTTOM))).isEqualTo(Rejection.OVERLAP);
        assertThat(rejection(rows(), BlockCommands.moveRowBlock(id(50), 11, Row.BOTTOM))).isEqualTo(Rejection.OVERLAP);
    }

    @Test
    void aDropPastTheRowEndIsOutOfRow() {
        assertThat(rejection(rows(), BlockCommands.moveRowBlock(id(50), 23, Row.BOTTOM))).isEqualTo(Rejection.OUT_OF_ROW);
    }

    @Test
    void aFullTargetRowIsALimitAndTheSourceKeepsTheBlock() {
        PanelContent c = withRows(EditorFixtures.withWidth(content(), 60), List.of(rowBlock(50, 0, 2)),
                IntStream.range(0, Limits.MAX_ROW_BLOCKS).mapToObj(i -> rowBlock(100 + i, i, 1)).toList());
        CommandResult.Rejected r = rejected(c, BlockCommands.moveRowBlock(id(50), 0, Row.BOTTOM));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("row blocks");
    }

    @Test
    void movingToTheCurrentRowBehavesLikeAMoveWithinTheRow() {
        PanelContent out = run(rows(), BlockCommands.moveRowBlock(id(50), 10, Row.TOP));
        assertThat(rowIds(out, Row.TOP)).containsExactly(id(51), id(50));
        assertThat(rowIds(out, Row.BOTTOM)).containsExactly(id(52), id(53));
    }

    @Test
    void aRailBlockCannotBeMovedBetweenRows() {
        assertThat(rejection(rows(), BlockCommands.moveRowBlock(id(40), 0, Row.BOTTOM))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void aMoveBetweenRowsLeavesRailsAndCablesUntouched() {
        PanelContent c = rows();
        PanelContent out = run(c, BlockCommands.moveRowBlock(id(50), 5, Row.BOTTOM));
        assertThat(out.terminalRow()).isNotSameAs(c.terminalRow());
        assertThat(out.rails()).isSameAs(c.rails());
        assertThat(out.inputCables()).isSameAs(c.inputCables());
    }

    // ---- moveBlockToOtherRow ----

    static Stream<Arguments> otherRowFree() {
        return Stream.of(Arguments.of(Row.TOP, Row.BOTTOM, 51, 6), Arguments.of(Row.BOTTOM, Row.TOP, 52, 3));
    }

    @ParameterizedTest(name = "{0} to {1}")
    @MethodSource("otherRowFree")
    void moveToOtherRowKeepsTheOffsetWhenItIsFree(Row from, Row to, int blockId, int offset) {
        PanelContent out = run(rows(), BlockCommands.moveBlockToOtherRow(id(blockId)));
        assertThat(BlockCommands.rowOfBlock(out, id(blockId))).contains(to);
        assertThat(out.row(to).stream().filter(b -> b.id().equals(id(blockId))).findFirst().orElseThrow()
                .offsetModules()).isEqualTo(offset);
        assertThat(rowIds(out, from)).doesNotContain(id(blockId));
        assertThat(PanelValidator.validateContent(out)).isEmpty();
    }

    @Test
    void moveToOtherRowTakesTheNearestFreeOffsetWhenThePlaceIsTaken() {
        PanelContent c = run(rows(), BlockCommands.addRowBlock(Row.BOTTOM, rowBlock(60, 0, 2))); // bottom [0,1)
        PanelContent out = run(c, BlockCommands.moveBlockToOtherRow(id(50)));
        // wanted 0 with width 2: [0,1) is taken, [1,3) is the nearest free slot
        assertThat(out.bottomTerminalRow().stream().filter(b -> b.id().equals(id(50))).findFirst().orElseThrow()
                .offsetModules()).isEqualTo(1);
    }

    @Test
    void aTieBetweenTwoFreeOffsetsPrefersTheLeftOne() {
        PanelContent c = withRows(EditorFixtures.withWidth(content(), 10), List.of(rowBlock(50, 4, 2)),
                List.of(rowBlock(51, 3, 4)));
        PanelContent out = run(c, BlockCommands.moveBlockToOtherRow(id(50)));
        // the 1-module block wants 4; free offsets 2 and 5 are both 2 away; the left one 2 is preferred
        assertThat(out.bottomTerminalRow().stream().filter(b -> b.id().equals(id(50))).findFirst().orElseThrow()
                .offsetModules()).isEqualTo(5);
    }

    @Test
    void moveToOtherRowKeepsTheWiresAttached() {
        PanelContent c = withAuto(rows(), 30, term(51, 1, ContactSide.BOTTOM), in(20, 0));
        PanelContent out = run(c, BlockCommands.moveBlockToOtherRow(id(51)));
        assertThat(out.wires().get(0).start()).isEqualTo(term(51, 1, ContactSide.BOTTOM));
        assertThat(Terminals.endpointPoint(layout(out), term(51, 1, ContactSide.BOTTOM))).isPresent();
    }

    @Test
    void moveToOtherRowIsRejectedWithRowNoRoomWhenTheOtherRowHasNoRoom() {
        PanelContent full = withRows(EditorFixtures.withWidth(content(), 4), List.of(rowBlock(50, 0, 2)),
                List.of(rowBlock(51, 0, 4), rowBlock(52, 2, 4)));
        assertThat(rejection(full, BlockCommands.moveBlockToOtherRow(id(50)))).isEqualTo(Rejection.ROW_NO_ROOM);
    }

    @Test
    void moveToOtherRowIsRejectedWhenTheBlockIsWiderThanTheFreeGaps() {
        PanelContent c = withRows(EditorFixtures.withWidth(content(), 6), List.of(rowBlock(50, 0, 6)),
                List.of(rowBlock(51, 1, 2), rowBlock(52, 4, 2)));
        assertThat(rejection(c, BlockCommands.moveBlockToOtherRow(id(50)))).isEqualTo(Rejection.ROW_NO_ROOM);
    }

    @ParameterizedTest
    @EnumSource(Row.class)
    void moveToOtherRowIsALimitWhenTheTargetRowHoldsSixtyBlocks(Row from) {
        PanelContent base = EditorFixtures.withWidth(content(), 60);
        List<TerminalBlock> sixty = IntStream.range(0, 60).mapToObj(i -> rowBlock(100 + i, i, 1)).toList();
        PanelContent c = from == Row.TOP ? withRows(base, List.of(rowBlock(50, 0, 2)), sixty)
                : withRows(base, sixty, List.of(rowBlock(50, 0, 2)));
        CommandResult.Rejected r = rejected(c, BlockCommands.moveBlockToOtherRow(id(50)));
        assertThat(r.reason()).isEqualTo(Rejection.LIMIT);
        assertThat(r.detail()).isEqualTo("row blocks");
    }

    @Test
    void moveToOtherRowRejectsAnUnknownIdAndARailBlock() {
        assertThat(rejection(rows(), BlockCommands.moveBlockToOtherRow(id(99)))).isEqualTo(Rejection.NOT_FOUND);
        assertThat(rejection(rows(), BlockCommands.moveBlockToOtherRow(id(40)))).isEqualTo(Rejection.NOT_FOUND);
    }

    @Test
    void twoMovesToTheOtherRowRestoreTheOriginalOffsets() {
        PanelContent c = rows();
        PanelContent back = run(run(c, BlockCommands.moveBlockToOtherRow(id(50))), BlockCommands.moveBlockToOtherRow(id(50)));
        assertThat(back.terminalRow()).isEqualTo(c.terminalRow());
        assertThat(back.bottomTerminalRow()).isEqualTo(c.bottomTerminalRow());
    }

    // ---- copy into rows ----

    static Stream<Arguments> copies() {
        return Stream.of(Arguments.of(Row.TOP, 50, Row.BOTTOM, 15), Arguments.of(Row.BOTTOM, 53, Row.TOP, 14),
                Arguments.of(Row.TOP, 50, Row.TOP, 10), Arguments.of(Row.BOTTOM, 52, Row.BOTTOM, 20));
    }

    @ParameterizedTest(name = "{0} block {1} into {2}")
    @MethodSource("copies")
    void copyingARowBlockKeepsSettingsTakesANewIdAndCarriesNoWires(Row from, int source, Row into, int offset) {
        PanelContent c = withAuto(rows(), 30, term(source, 0, ContactSide.TOP), cw(2));
        TerminalBlock original = Stream.concat(c.terminalRow().stream(), c.bottomTerminalRow().stream())
                .filter(b -> b.id().equals(id(source))).findFirst().orElseThrow();
        CommandResult.Applied res = runResult(c, ElementCommands.copyItem(id(source), id(70),
                new ElementCommands.CopyTarget.InRow(into), offset));
        TerminalBlock copy = res.content().row(into).stream().filter(b -> b.id().equals(id(70))).findFirst().orElseThrow();
        assertThat(copy).isEqualTo(new TerminalBlock(id(70), offset, original.widthModules(), original.terminalCount(),
                original.colour(), original.label()));
        assertThat(Stream.concat(res.content().terminalRow().stream(), res.content().bottomTerminalRow().stream())
                .toList()).contains(original);
        assertThat(res.content().wires()).hasSize(1);
        assertThat(res.removedWires()).isZero();
        assertThat(PanelValidator.validateContent(res.content())).isEmpty();
    }

    @Test
    void aRowBlockCopyOntoATakenPlacePastTheEndOrIntoAFullRowIsRejected() {
        PanelContent c = rows();
        assertThat(rejection(c, ElementCommands.copyItem(id(50), id(70), new ElementCommands.CopyTarget.InRow(Row.TOP), 0)))
                .isEqualTo(Rejection.OVERLAP);
        assertThat(rejection(c, ElementCommands.copyItem(id(50), id(70), new ElementCommands.CopyTarget.InRow(Row.BOTTOM), 3)))
                .isEqualTo(Rejection.OVERLAP);
        assertThat(rejection(c, ElementCommands.copyItem(id(50), id(70), new ElementCommands.CopyTarget.InRow(Row.BOTTOM), 23)))
                .isEqualTo(Rejection.OUT_OF_ROW);
        assertThat(rejection(c, ElementCommands.copyItem(id(50), id(52), new ElementCommands.CopyTarget.InRow(Row.BOTTOM), 15)))
                .isEqualTo(Rejection.DUPLICATE_ID);
        PanelContent full = withRows(EditorFixtures.withWidth(content(), 60), List.of(rowBlock(50, 0, 2)),
                IntStream.range(0, 60).mapToObj(i -> rowBlock(100 + i, i, 1)).toList());
        assertThat(rejection(full, ElementCommands.copyItem(id(50), id(70), new ElementCommands.CopyTarget.InRow(Row.BOTTOM), 0)))
                .isEqualTo(Rejection.LIMIT);
    }

    // ---- other commands on row blocks ----

    @ParameterizedTest
    @EnumSource(Row.class)
    void updateBlockGrowsARowBlockWithinFreeSpaceAndFollowsCeilHalfWidth(Row row) {
        int blockId = row == Row.TOP ? 50 : 52;
        PanelContent out = run(rows(), BlockCommands.updateBlock(id(blockId), BlockPatch.none().withTerminalCount(4)));
        TerminalBlock b = out.row(row).stream().filter(x -> x.id().equals(id(blockId))).findFirst().orElseThrow();
        assertThat(b.terminalCount()).isEqualTo(4);
        assertThat(b.widthModules()).isEqualTo(2);
    }

    @Test
    void growingARowBlockIntoANeighbourOrPastTheEndIsRejected() {
        assertThat(rejection(rows(), BlockCommands.updateBlock(id(50), BlockPatch.none().withTerminalCount(14))))
                .isEqualTo(Rejection.OVERLAP);
        assertThat(rejection(rows(), BlockCommands.updateBlock(id(53), BlockPatch.none().withTerminalCount(60))))
                .isEqualTo(Rejection.OUT_OF_ROW);
    }
}
