package app.electrical.app.panels;

import app.electrical.app.Background;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.ImportItem;
import app.electrical.core.storage.PanelImporter;
import app.electrical.core.storage.PanelListing;
import app.electrical.core.storage.PanelStore;
import app.electrical.core.storage.Pagination;
import app.electrical.core.storage.SaveResult;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;

/**
 * State of the panel list and the trash (the counterpart of the online panels store). Storage calls run on the
 * {@link Background} worker; every property is read and written on the FX thread only. A mutation reloads the
 * lists afterwards and steps back a page when the current one became empty.
 */
public final class PanelsModel {

    private record Outcome<T>(Optional<T> value, Optional<Throwable> failure, Optional<PanelListing> listing,
                              Optional<Throwable> reloadFailure) {
    }

    private static final PanelListing EMPTY = new PanelListing(List.of(), List.of(), List.of());

    private final PanelStore store;
    private final Background background;

    /** The editing session with unsaved changes of the panel that was left last (one, like the web editor). */
    private String keptId = "";
    private EditorSession kept;

    private final ObjectProperty<PanelListing> listing = new SimpleObjectProperty<>(EMPTY);
    private final IntegerProperty page = new SimpleIntegerProperty(1);
    private final IntegerProperty trashPage = new SimpleIntegerProperty(1);
    private final BooleanProperty loaded = new SimpleBooleanProperty(false);
    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    /** The last failure of a screen-level action, {@code null} when there is none. */
    private final ObjectProperty<Throwable> error = new SimpleObjectProperty<>();

    public PanelsModel(PanelStore store, Background background) {
        this.store = store;
        this.background = background;
    }

    public ObjectProperty<PanelListing> listingProperty() {
        return listing;
    }

    public IntegerProperty pageProperty() {
        return page;
    }

    public IntegerProperty trashPageProperty() {
        return trashPage;
    }

    public BooleanProperty loadedProperty() {
        return loaded;
    }

    public BooleanProperty busyProperty() {
        return busy;
    }

    public ObjectProperty<Throwable> errorProperty() {
        return error;
    }

    public List<StoredPanel> activeOnPage() {
        return Pagination.slice(listing.get().active(), page.get(), PanelListing.PAGE_SIZE);
    }

    public List<StoredPanel> trashedOnPage() {
        return Pagination.slice(listing.get().trashed(), trashPage.get(), PanelListing.PAGE_SIZE);
    }

    public int pages() {
        return Pagination.pageCount(listing.get().active().size(), PanelListing.PAGE_SIZE);
    }

    public int trashPages() {
        return Pagination.pageCount(listing.get().trashed().size(), PanelListing.PAGE_SIZE);
    }

    /** Remembers the unsaved session of a panel that is left, replacing an earlier one. */
    public void keep(String id, EditorSession session) {
        keptId = id;
        kept = session;
    }

    /** Whether a session with unsaved changes is kept in memory (it would be lost when the application exits). */
    public boolean hasKept() {
        return kept != null;
    }

    /** The kept session of this panel (removed from the memory), or null when there is none. */
    public EditorSession takeKept(String id) {
        EditorSession session = keptId.equals(id) ? kept : null;
        discardKept(id);
        return session;
    }

    private void discardKept(String id) {
        if (keptId.equals(id)) {
            keptId = "";
            kept = null;
        }
    }

    /** A status text for the editor of one panel, shown when it opens (e.g. after "Save as"). */
    public record Notice(String text, boolean error) {
    }

    private String noticeId = "";
    private Notice notice;

    /** Leaves {@code notice} for the editor that opens {@code id} next. */
    public void leaveNotice(String id, Notice notice) {
        noticeId = id;
        this.notice = notice;
    }

    /** The notice left for this panel (removed), or null when there is none. */
    public Notice takeNotice(String id) {
        Notice found = noticeId.equals(id) ? notice : null;
        noticeId = "";
        notice = null;
        return found;
    }

    public void clearError() {
        error.set(null);
    }

    // ---- loading ----

    /** Reads the data directory again. */
    public void reload() {
        error.set(null);
        busy.set(true);
        background.run(store::list, result -> {
            busy.set(false);
            apply(result);
            loaded.set(true);
        }, failure -> {
            busy.set(false);
            loaded.set(true);
            error.set(failure);
        });
    }

    /** Loads one panel and maps it on the worker thread; the callbacks run on the FX thread. */
    public <T> void load(String id, Function<StoredPanel, T> mapper, Consumer<T> onSuccess,
                         Consumer<Throwable> onFailure) {
        background.run(() -> mapper.apply(store.load(id)), onSuccess, onFailure);
    }

    public void showPage(int target) {
        page.set(Pagination.clamp(target, listing.get().active().size(), PanelListing.PAGE_SIZE));
    }

    public void showTrashPage(int target) {
        trashPage.set(Pagination.clamp(target, listing.get().trashed().size(), PanelListing.PAGE_SIZE));
    }

    // ---- mutations with their own error handling (dialogs show the failure) ----

    public void create(String name, Consumer<StoredPanel> onSuccess, Consumer<Throwable> onFailure) {
        mutate(() -> store.create(name), onSuccess, onFailure);
    }

    public void rename(String id, String name, Consumer<StoredPanel> onSuccess, Consumer<Throwable> onFailure) {
        mutate(() -> store.rename(id, name), onSuccess, onFailure);
    }

    public void duplicate(String id, String name, Consumer<StoredPanel> onSuccess, Consumer<Throwable> onFailure) {
        mutate(() -> store.duplicate(id, name), onSuccess, onFailure);
    }

    /** Creates a new panel with the given content (editor "Save as"); the lists are reloaded afterwards. */
    public void createFrom(String name, PanelContent content, Consumer<SaveResult> onSuccess,
                           Consumer<Throwable> onFailure) {
        mutate(() -> store.createFrom(name, content), onSuccess, onFailure);
    }

    /** Saves the edited content of a panel off the FX thread (the editor shows the outcome itself). */
    public void saveContent(String id, PanelContent content,
                            Consumer<SaveResult> onSuccess,
                            Consumer<Throwable> onFailure) {
        background.run(() -> store.saveContent(id, content), onSuccess, onFailure);
    }

    // ---- mutations whose failure is shown on the screen ----

    /** Writes a panel to a file chosen by the user (panel file format). */
    public void exportPanel(String id, Path target) {
        screenMutation(() -> {
            store.exportTo(id, target);
            return id;
        });
    }

    /**
     * Imports a panel file as a new panel; {@code conflictSuffix} is appended to a name that is taken and
     * {@code onImported} gets the new panel.
     */
    public void importPanel(Path source, String conflictSuffix, Consumer<StoredPanel> onImported) {
        screenMutation(() -> store.importPanel(source, conflictSuffix), onImported);
    }

    /** Imports several panel files and zip bundles; the callback gets one item per panel (or failed archive). */
    public void importAll(List<Path> files, String conflictSuffix, Consumer<List<ImportItem>> onDone) {
        screenMutation(() -> PanelImporter.importAll(store, files, conflictSuffix), onDone);
    }

    /** Writes all active panels as a zip bundle to a file chosen by the user. */
    public void exportAll(Path target) {
        screenMutation(() -> store.exportAllTo(target));
    }

    public void moveToTrash(String id) {
        screenMutation(() -> {
            store.moveToTrash(id);
            return id;
        }, this::discardKept);
    }

    /** Moves the panel of the open editor to the trash; its unsaved session is dropped. */
    public void moveToTrash(String id, Runnable onDone, Consumer<Throwable> onFailure) {
        mutate(() -> {
            store.moveToTrash(id);
            return id;
        }, done -> {
            discardKept(id);
            onDone.run();
        }, onFailure);
    }

    public void restore(String id) {
        screenMutation(() -> store.restore(id));
    }

    public void deletePermanently(String id) {
        screenMutation(() -> {
            store.deletePermanently(id);
            return id;
        }, this::discardKept);
    }

    /** Deletes every panel in the trash for good; their unsaved sessions are dropped. */
    public void emptyTrash() {
        List<String> ids = listing.get().trashed().stream().map(StoredPanel::id).toList();
        // a trashed panel has no kept session (it is dropped when the panel goes to the trash); defensive
        screenMutation(store::emptyTrash, done -> ids.forEach(this::discardKept));
    }

    private <T> void screenMutation(Callable<T> operation) {
        screenMutation(operation, done -> { });
    }

    private <T> void screenMutation(Callable<T> operation, Consumer<T> onSuccess) {
        error.set(null);
        mutate(operation, onSuccess, error::set);
    }

    /**
     * Runs the mutation, then reloads the lists as a separate step (also after a failed mutation, so the screen
     * never shows stale data). A failed reload is reported as the screen error, never as a failed mutation.
     */
    private <T> void mutate(Callable<T> operation, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        busy.set(true);
        background.run(() -> attempt(operation), outcome -> {
            busy.set(false);
            outcome.listing().ifPresent(this::apply);
            outcome.reloadFailure().ifPresent(error::set);
            if (outcome.failure().isPresent()) {
                onFailure.accept(outcome.failure().get());
            } else {
                onSuccess.accept(outcome.value().orElseThrow());
            }
        }, failure -> {
            busy.set(false);
            onFailure.accept(failure);
        });
    }

    private <T> Outcome<T> attempt(Callable<T> operation) {
        T value = null;
        Throwable failure = null;
        try {
            value = operation.call();
        } catch (Exception e) {
            failure = e;
        }
        PanelListing fresh = null;
        Throwable reloadFailure = null;
        try {
            fresh = store.list();
        } catch (Exception e) {
            reloadFailure = e;
        }
        return new Outcome<>(Optional.ofNullable(value), Optional.ofNullable(failure), Optional.ofNullable(fresh),
                Optional.ofNullable(reloadFailure));
    }

    private void apply(PanelListing fresh) {
        listing.set(fresh);
        page.set(Pagination.clamp(page.get(), fresh.active().size(), PanelListing.PAGE_SIZE));
        trashPage.set(Pagination.clamp(trashPage.get(), fresh.trashed().size(), PanelListing.PAGE_SIZE));
    }
}
