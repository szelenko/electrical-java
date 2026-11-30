package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.content;
import static app.electrical.core.editor.EditorFixtures.dev;
import static app.electrical.core.editor.EditorFixtures.rail;
import static app.electrical.core.editor.EditorFixtures.withRails;
import static app.electrical.core.editor.EditorFixtures.world;
import static app.electrical.core.support.Panels.id;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Device;
import app.electrical.core.model.PanelContent;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Snapshot undo/redo of an open panel: history, redo clearing, the 200-step cap, dirty flag, read-only. */
class EditorSessionTest {

    private static final String ADD = "editor.history.addRail";

    private static PanelContent switchable() {
        return withRails(content(), rail(10, 150, dev(20, 0, 1, 1)));
    }

    private static boolean on(PanelContent c) {
        return ((Device) c.rails().get(0).elements().get(0)).on();
    }

    @Test
    void aFreshSessionHasNothingToUndoOrRedoAndIsClean() {
        PanelContent c = world();
        EditorSession s = new EditorSession(c, false);
        assertThat(s.content()).isSameAs(c);
        assertThat(s.savedContent()).isSameAs(c);
        assertThat(s.canUndo()).isFalse();
        assertThat(s.canRedo()).isFalse();
        assertThat(s.dirty()).isFalse();
        assertThat(s.undoLabel()).isEmpty();
        assertThat(s.redoLabel()).isEmpty();
        assertThat(s.undo()).isEmpty();
        assertThat(s.redo()).isEmpty();
    }

    @Test
    void anAppliedCommandRecordsOneHistoryEntryAndMarksTheSessionDirty() {
        PanelContent c = world();
        EditorSession s = new EditorSession(c, false);
        CommandResult res = s.apply(RailCommands.addRail(id(12)), ADD);
        assertThat(res.ok()).isTrue();
        assertThat(s.content()).isNotSameAs(c);
        assertThat(s.dirty()).isTrue();
        assertThat(s.canUndo()).isTrue();
        assertThat(s.undoLabel()).contains(ADD);
    }

    @Test
    void undoAndRedoSwapTheExactSnapshotsAndReturnTheLabel() {
        PanelContent c = world();
        EditorSession s = new EditorSession(c, false);
        s.apply(RailCommands.addRail(id(12)), ADD);
        PanelContent changed = s.content();
        assertThat(s.undo()).contains(ADD);
        assertThat(s.content()).isSameAs(c);
        assertThat(s.dirty()).isFalse();
        assertThat(s.canRedo()).isTrue();
        assertThat(s.redoLabel()).contains(ADD);
        assertThat(s.redo()).contains(ADD);
        assertThat(s.content()).isSameAs(changed);
        assertThat(s.canRedo()).isFalse();
        assertThat(s.dirty()).isTrue();
    }

    @Test
    void aNewCommandAfterAnUndoClearsTheRedoHistory() {
        EditorSession s = new EditorSession(world(), false);
        s.apply(RailCommands.addRail(id(12)), ADD);
        s.undo();
        assertThat(s.canRedo()).isTrue();
        s.apply(RailCommands.addRail(id(13)), ADD);
        assertThat(s.canRedo()).isFalse();
        assertThat(s.redo()).isEmpty();
        assertThat(s.content().rails()).extracting(r -> r.id()).contains(id(13)).doesNotContain(id(12));
    }

    @Test
    void aRejectedCommandRecordsNothingAndKeepsTheRedoHistory() {
        EditorSession s = new EditorSession(world(), false);
        s.apply(RailCommands.addRail(id(12)), ADD);
        s.undo();
        PanelContent before = s.content();
        CommandResult res = s.apply(RailCommands.removeRail(id(99)), "editor.history.removeRail");
        assertThat(res).isInstanceOf(CommandResult.Rejected.class);
        assertThat(((CommandResult.Rejected) res).reason()).isEqualTo(Rejection.NOT_FOUND);
        assertThat(s.content()).isSameAs(before);
        assertThat(s.canUndo()).isFalse();
        assertThat(s.canRedo()).isTrue();
    }

    @Test
    void aNoOpCommandRecordsNothingAndKeepsTheRedoHistory() {
        EditorSession s = new EditorSession(world(), false);
        s.apply(RailCommands.addRail(id(12)), ADD);
        s.undo();
        CommandResult res = s.apply(RailCommands.setRailSpacing(id(10), 1500), "editor.history.changeRailSpacing");
        assertThat(res.ok()).isTrue();
        assertThat(s.canUndo()).isFalse();
        assertThat(s.canRedo()).isTrue();
        assertThat(s.dirty()).isFalse();
    }

    @Test
    void severalStepsUndoInReverseOrderWithTheirLabels() {
        EditorSession s = new EditorSession(world(), false);
        s.apply(RailCommands.addRail(id(12)), "a");
        s.apply(RailCommands.addRail(id(13)), "b");
        s.apply(RailCommands.addRail(id(14)), "c");
        assertThat(s.undo()).contains("c");
        assertThat(s.undo()).contains("b");
        assertThat(s.undoLabel()).contains("a");
        assertThat(s.redoLabel()).contains("b");
        assertThat(s.redo()).contains("b");
        assertThat(s.redo()).contains("c");
        assertThat(s.redo()).isEmpty();
    }

    @Test
    void undoingBackToTheSavedStateIsCleanAgain() {
        EditorSession s = new EditorSession(switchable(), false);
        s.apply(ElementCommands.toggleElement(id(20)), "editor.history.toggle");
        s.apply(ElementCommands.toggleElement(id(20)), "editor.history.toggle");
        // two toggles produce an equal (not identical) content: still clean
        assertThat(s.dirty()).isFalse();
        s.undo();
        assertThat(s.dirty()).isTrue();
    }

    @Test
    void markSavedMakesTheSnapshotTheCleanStateAndKeepsTheHistory() {
        EditorSession s = new EditorSession(world(), false);
        s.apply(RailCommands.addRail(id(12)), ADD);
        PanelContent snapshot = s.content();
        s.apply(RailCommands.addRail(id(13)), ADD);
        s.markSaved(snapshot);
        assertThat(s.savedContent()).isSameAs(snapshot);
        assertThat(s.dirty()).isTrue(); // edited after the snapshot was taken
        s.undo();
        assertThat(s.dirty()).isFalse();
        assertThat(s.canUndo()).isTrue();
        s.undo();
        assertThat(s.dirty()).isTrue();
    }

    @Test
    void theHistoryKeepsAtMostTwoHundredSteps() {
        assertThat(EditorSession.HISTORY_LIMIT).isEqualTo(200);
        EditorSession s = new EditorSession(switchable(), false);
        IntStream.range(0, 250).forEach(i -> s.apply(ElementCommands.toggleElement(id(20)), "t" + i));
        int undone = 0;
        while (s.undo().isPresent()) {
            undone++;
        }
        assertThat(undone).isEqualTo(200);
        assertThat(s.canUndo()).isFalse();
    }

    @Test
    void theOldestStepIsDroppedFirstWhenTheCapIsExceeded() {
        EditorSession s = new EditorSession(switchable(), false);
        s.apply(ElementCommands.toggleElement(id(20)), "first");
        IntStream.range(0, 200).forEach(i -> s.apply(ElementCommands.toggleElement(id(20)), "later"));
        String last = null;
        while (s.canUndo()) {
            last = s.undo().orElseThrow();
        }
        assertThat(last).isEqualTo("later");
        // the very first toggle can no longer be undone: 201 toggles leave the panel switched off at the start of history
        assertThat(on(s.content())).isFalse();
    }

    @Test
    void exactlyTwoHundredStepsAreAllKept() {
        EditorSession s = new EditorSession(switchable(), false);
        IntStream.range(0, 200).forEach(i -> s.apply(ElementCommands.toggleElement(id(20)), "t"));
        int undone = 0;
        while (s.undo().isPresent()) {
            undone++;
        }
        assertThat(undone).isEqualTo(200);
        assertThat(on(s.content())).isTrue();
    }

    @Test
    void aReadOnlySessionRefusesCommandsAndHasNoUndoOrRedo() {
        PanelContent c = world();
        EditorSession s = new EditorSession(c, true);
        assertThat(s.readOnly()).isTrue();
        CommandResult res = s.apply(RailCommands.addRail(id(12)), ADD);
        assertThat(res).isInstanceOf(CommandResult.Rejected.class);
        assertThat(((CommandResult.Rejected) res).reason()).isEqualTo(Rejection.READ_ONLY);
        assertThat(s.content()).isSameAs(c);
        assertThat(s.canUndo()).isFalse();
        assertThat(s.canRedo()).isFalse();
        assertThat(s.undo()).isEmpty();
        assertThat(s.redo()).isEmpty();
        assertThat(s.dirty()).isFalse();
    }

    @Test
    void existsFollowsTheCurrentContentThroughCommandsAndUndo() {
        EditorSession s = new EditorSession(world(), false);
        ItemRef rail = new ItemRef(ItemRef.Kind.RAIL, id(11));
        ItemRef wire = new ItemRef(ItemRef.Kind.WIRE, id(33));
        assertThat(s.exists(rail)).isTrue();
        assertThat(s.exists(wire)).isTrue();
        s.apply(RailCommands.removeRail(id(11)), "editor.history.removeRail");
        assertThat(s.exists(rail)).isFalse();
        assertThat(s.exists(wire)).isFalse();
        s.undo();
        assertThat(s.exists(rail)).isTrue();
        assertThat(s.exists(wire)).isTrue();
    }

    @Test
    void undoRestoresAnItemAndItsWiresRemovedByACascade() {
        PanelContent c = world();
        EditorSession s = new EditorSession(c, false);
        CommandResult res = s.apply(ElementCommands.removeElement(id(20)), "editor.history.removeElement");
        assertThat(((CommandResult.Applied) res).removedWires()).isEqualTo(2);
        s.undo();
        assertThat(s.content()).isSameAs(c);
        assertThat(s.content().wires()).hasSize(4);
    }

    @Test
    void historyEntriesRejectNullParts() {
        PanelContent c = world();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new EditorSession.HistoryEntry(null, c, c))
                .isInstanceOf(NullPointerException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new EditorSession(null, false))
                .isInstanceOf(NullPointerException.class);
    }
}
