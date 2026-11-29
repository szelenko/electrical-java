package app.electrical.core.editor;

import app.electrical.core.model.PanelContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The open panel while it is edited: the current immutable content, an undo/redo history of
 * {@code {label, before, after}} snapshots (one entry per applied command, capped at {@link #HISTORY_LIMIT}) and the
 * last saved content for the dirty flag. Not thread-safe; the UI wraps it with observable properties.
 */
public final class EditorSession {

    /** Maximum number of undo steps kept. */
    public static final int HISTORY_LIMIT = 200;

    /**
     * One undo step.
     *
     * @param label message key of the action's name (e.g. {@code editor.history.addBreaker}), translated where shown
     */
    public record HistoryEntry(String label, PanelContent before, PanelContent after) {
        public HistoryEntry {
            Objects.requireNonNull(label);
            Objects.requireNonNull(before);
            Objects.requireNonNull(after);
        }
    }

    private final boolean readOnly;
    private PanelContent content;
    private PanelContent saved;
    private final List<HistoryEntry> undoStack = new ArrayList<>();
    private final List<HistoryEntry> redoStack = new ArrayList<>();

    /** A session over {@code content}, which counts as saved; {@code readOnly} (a trashed panel) refuses commands. */
    public EditorSession(PanelContent content, boolean readOnly) {
        this.content = Objects.requireNonNull(content);
        this.saved = content;
        this.readOnly = readOnly;
    }

    public PanelContent content() {
        return content;
    }

    public PanelContent savedContent() {
        return saved;
    }

    public boolean readOnly() {
        return readOnly;
    }

    /** Whether the content differs from the last saved one (undoing back to the saved state is clean again). */
    public boolean dirty() {
        return content != saved && !content.equals(saved);
    }

    public boolean canUndo() {
        return !readOnly && !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !readOnly && !redoStack.isEmpty();
    }

    /** The name of the action an undo would revert. */
    public Optional<String> undoLabel() {
        return undoStack.isEmpty() ? Optional.empty() : Optional.of(undoStack.get(undoStack.size() - 1).label());
    }

    /** The name of the action a redo would repeat. */
    public Optional<String> redoLabel() {
        return redoStack.isEmpty() ? Optional.empty() : Optional.of(redoStack.get(redoStack.size() - 1).label());
    }

    /** Whether the referenced item exists in the current content (selection invalidation). */
    public boolean exists(ItemRef ref) {
        return ContentIndex.of(content).exists(ref);
    }

    /**
     * Runs a command; one history entry per applied command that changed the content. A rejected or no-op command
     * records nothing and leaves the redo history alone; an applied one clears it.
     */
    public CommandResult apply(Command command, String label) {
        if (readOnly) {
            return new CommandResult.Rejected(Rejection.READ_ONLY, "");
        }
        PanelContent before = content;
        CommandResult result = command.apply(before);
        if (!(result instanceof CommandResult.Applied applied)) {
            return result;
        }
        PanelContent after = applied.content();
        if (after == before || after.equals(before)) {
            return result;
        }
        undoStack.add(new HistoryEntry(label, before, after));
        if (undoStack.size() > HISTORY_LIMIT) {
            undoStack.remove(0);
        }
        redoStack.clear();
        content = after;
        return result;
    }

    /** Reverts the last applied command; returns its label, empty when there is nothing to undo. */
    public Optional<String> undo() {
        if (!canUndo()) {
            return Optional.empty();
        }
        HistoryEntry entry = undoStack.remove(undoStack.size() - 1);
        redoStack.add(entry);
        content = entry.before();
        return Optional.of(entry.label());
    }

    /** Repeats the last undone command; returns its label, empty when there is nothing to redo. */
    public Optional<String> redo() {
        if (!canRedo()) {
            return Optional.empty();
        }
        HistoryEntry entry = redoStack.remove(redoStack.size() - 1);
        undoStack.add(entry);
        content = entry.after();
        return Optional.of(entry.label());
    }

    /**
     * Records that {@code snapshot} (the exact content that was written) is now the saved content; the current
     * content and the history stay (the user may have kept editing while the save ran).
     */
    public void markSaved(PanelContent snapshot) {
        this.saved = Objects.requireNonNull(snapshot);
    }
}
