package app.electrical.app.panels;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Sample;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.format.PanelCodec;
import app.electrical.core.model.Panel;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.PanelListing;
import app.electrical.core.storage.PanelStore;
import app.electrical.core.storage.PanelStoreException;
import app.electrical.core.storage.UnreadableReason;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** The panel list view model against a real store in a temporary directory: lists, mutations, errors, pages. */
@ExtendWith(ApplicationExtension.class)
class PanelsModelTest {

    @TempDir
    Path dir;

    private PanelStore store;
    private Background background;
    private PanelsModel model;
    private final Messages messages = new Messages();

    @Start
    void start(Stage stage) {
        // the FX toolkit is needed for the background callbacks
    }

    @BeforeEach
    void open() throws PanelStoreException {
        store = PanelStore.open(dir);
        background = new Background();
        model = new PanelsModel(store, background);
    }

    @AfterEach
    void close() throws Exception {
        // pending reloads (queued by a callback of an earlier mutation) finish before the worker stops and the store
        // closes, so no background work ever meets a closed store
        await(() -> !model.busyProperty().get());
        background.shutdown();
        store.close();
    }

    /** Result of a mutation with its own callbacks. */
    private static final class Result {
        final AtomicReference<StoredPanel> value = new AtomicReference<>();
        final AtomicReference<Throwable> failure = new AtomicReference<>();

        boolean done() {
            return value.get() != null || failure.get() != null;
        }

        PanelStoreException.Kind kind() {
            return ((PanelStoreException) failure.get()).kind();
        }
    }

    private Result create(FxRobot robot, String name) throws Exception {
        Result result = new Result();
        onFx(robot, () -> model.create(name, result.value::set, result.failure::set));
        await(result::done);
        return result;
    }

    private void reload(FxRobot robot) throws Exception {
        onFx(robot, model::reload);
        await(() -> model.loadedProperty().get() && !model.busyProperty().get());
    }

    private void settled(Supplier<Boolean> condition) throws Exception {
        await(() -> !model.busyProperty().get() && condition.get());
    }

    // ---- loading ----

    @Test
    void beforeTheFirstLoadNothingIsLoadedAndTheListIsEmpty() {
        assertThat(model.loadedProperty().get()).isFalse();
        assertThat(model.activeOnPage()).isEmpty();
        assertThat(model.pages()).isEqualTo(1);
    }

    @Test
    void reloadListsTheStoredPanelsAndMarksTheModelLoaded(FxRobot robot) throws Exception {
        store.create("A");
        store.create("B");

        reload(robot);

        assertThat(model.activeOnPage()).extracting(StoredPanel::name).containsExactlyInAnyOrder("A", "B");
        assertThat(model.errorProperty().get()).isNull();
    }

    // ---- create / rename / duplicate ----

    @Test
    void createAddsThePanelAndReloadsTheList(FxRobot robot) throws Exception {
        Result result = create(robot, "  Щит 1  ");

        assertThat(result.value.get().name()).isEqualTo("Щит 1");
        settled(() -> model.activeOnPage().size() == 1);
        assertThat(model.activeOnPage().get(0).id()).isEqualTo(result.value.get().id());
    }

    @Test
    void createWithATakenNameInAnyCaseIsAConflictAndAddsNothing(FxRobot robot) throws Exception {
        create(robot, "Щит");

        Result duplicate = create(robot, " щИТ ");

        assertThat(duplicate.kind()).isEqualTo(PanelStoreException.Kind.NAME_CONFLICT);
        settled(() -> model.activeOnPage().size() == 1);
        assertThat(StoreErrors.describe(messages, duplicate.failure.get()))
                .isEqualTo("Щит із такою назвою вже існує. Оберіть іншу назву.");
        assertThat(model.busyProperty().get()).isFalse();
    }

    @Test
    void createWithABlankOrTooLongNameIsInvalidWithAReadableText(FxRobot robot) throws Exception {
        Result blank = create(robot, "   ");
        Result tooLong = create(robot, "x".repeat(101));

        assertThat(blank.kind()).isEqualTo(PanelStoreException.Kind.INVALID);
        assertThat(StoreErrors.describe(messages, blank.failure.get())).isEqualTo(messages.get("violations.name.blank"));
        assertThat(tooLong.kind()).isEqualTo(PanelStoreException.Kind.INVALID);
        assertThat(StoreErrors.describe(messages, tooLong.failure.get())).contains("100");
        assertThat(store.list().active()).isEmpty();
    }

    @Test
    void renameChangesTheNameButNotTheId(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        Result renamed = new Result();

        onFx(robot, () -> model.rename(a.id(), "Нова", renamed.value::set, renamed.failure::set));
        await(renamed::done);

        assertThat(renamed.value.get().id()).isEqualTo(a.id());
        assertThat(store.load(a.id()).name()).isEqualTo("Нова");
    }

    @Test
    void renamingToTheNameOfAnotherPanelIsAConflictAndRenamingToItsOwnNameInOtherCaseIsAllowed(FxRobot robot)
            throws Exception {
        StoredPanel a = store.create("A");
        store.create("B");
        Result conflict = new Result();
        Result sameInOtherCase = new Result();

        onFx(robot, () -> model.rename(a.id(), "b", conflict.value::set, conflict.failure::set));
        await(conflict::done);
        onFx(robot, () -> model.rename(a.id(), "a", sameInOtherCase.value::set, sameInOtherCase.failure::set));
        await(sameInOtherCase::done);

        assertThat(conflict.kind()).isEqualTo(PanelStoreException.Kind.NAME_CONFLICT);
        assertThat(sameInOtherCase.value.get().name()).isEqualTo("a");
    }

    @Test
    void renamingAMissingPanelIsNotFound(FxRobot robot) throws Exception {
        Result result = new Result();

        onFx(robot, () -> model.rename("00000000-0000-4000-8000-0000000000aa", "X", result.value::set,
                result.failure::set));
        await(result::done);

        assertThat(result.kind()).isEqualTo(PanelStoreException.Kind.NOT_FOUND);
        assertThat(StoreErrors.describe(messages, result.failure.get())).isEqualTo(messages.get("panels.view.notFound"));
    }

    @Test
    void duplicateMakesANewPanelWithTheSameContent(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        Result copy = new Result();

        onFx(robot, () -> model.duplicate(a.id(), "A копія", copy.value::set, copy.failure::set));
        await(copy::done);

        assertThat(copy.value.get().id()).isNotEqualTo(a.id());
        assertThat(copy.value.get().panel().content()).isEqualTo(a.panel().content());
        settled(() -> model.activeOnPage().size() == 2);
    }

    @Test
    void duplicateWithATakenNameIsAConflict(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        Result copy = new Result();

        onFx(robot, () -> model.duplicate(a.id(), "a", copy.value::set, copy.failure::set));
        await(copy::done);

        assertThat(copy.kind()).isEqualTo(PanelStoreException.Kind.NAME_CONFLICT);
        assertThat(store.list().active()).hasSize(1);
    }

    // ---- trash / restore ----

    @Test
    void aTrashedPanelLeavesTheListAndAppearsInTheTrash(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        reload(robot);

        onFx(robot, () -> model.moveToTrash(a.id()));

        settled(() -> model.activeOnPage().isEmpty() && model.trashedOnPage().size() == 1);
        assertThat(model.trashedOnPage().get(0).id()).isEqualTo(a.id());
        assertThat(model.errorProperty().get()).isNull();
    }

    @Test
    void restoreBringsThePanelBack(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        store.moveToTrash(a.id());
        reload(robot);

        onFx(robot, () -> model.restore(a.id()));

        settled(() -> model.trashedOnPage().isEmpty() && model.activeOnPage().size() == 1);
    }

    @Test
    void restoreWhileAnActivePanelHasTheSameNameFailsWithTheConflictHint(FxRobot robot) throws Exception {
        StoredPanel first = store.create("A");
        store.moveToTrash(first.id());
        store.create("a");
        reload(robot);

        onFx(robot, () -> model.restore(first.id()));

        await(() -> model.errorProperty().get() != null);
        assertThat(((PanelStoreException) model.errorProperty().get()).kind())
                .isEqualTo(PanelStoreException.Kind.NAME_CONFLICT);
        // the panel stays in the trash and the lists are still fresh
        settled(() -> model.trashedOnPage().size() == 1 && model.activeOnPage().size() == 1);
        TrashScreen screen = onFxValue(robot, () -> new TrashScreen(messages, model));
        app.electrical.app.testing.Fx.show(robot, (javafx.scene.Parent) screen.node());
        Label error = (Label) screen.node().lookup("#errorMessage");
        assertThat(error.getText()).contains(messages.get("errors.api.panel_name_conflict"))
                .contains(messages.get("panels.trash.renameHint"));
    }

    @Test
    void aTrashedPanelCanBeRenamedWithoutTheUniquenessCheckToResolveTheConflict(FxRobot robot) throws Exception {
        StoredPanel first = store.create("A");
        store.moveToTrash(first.id());
        store.create("A");
        reload(robot);
        Result renamed = new Result();

        onFx(robot, () -> model.rename(first.id(), "A старий", renamed.value::set, renamed.failure::set));
        await(renamed::done);
        onFx(robot, () -> model.restore(first.id()));

        settled(() -> model.trashedOnPage().isEmpty() && model.activeOnPage().size() == 2);
    }

    @Test
    void restoringAnActivePanelIsRefused(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        reload(robot);

        onFx(robot, () -> model.restore(a.id()));

        await(() -> model.errorProperty().get() != null);
        assertThat(((PanelStoreException) model.errorProperty().get()).kind())
                .isEqualTo(PanelStoreException.Kind.NOT_IN_TRASH);
    }

    @Test
    void deletePermanentlyRemovesATrashedPanelOnly(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        StoredPanel b = store.create("B");
        store.moveToTrash(b.id());
        reload(robot);

        onFx(robot, () -> model.deletePermanently(a.id()));
        await(() -> model.errorProperty().get() != null);
        assertThat(Files.exists(dir.resolve(a.id() + ".json"))).isTrue();

        onFx(robot, () -> model.deletePermanently(b.id()));
        settled(() -> model.trashedOnPage().isEmpty());
        assertThat(Files.exists(dir.resolve(b.id() + ".json"))).isFalse();
    }

    @Test
    void aNewActionClearsTheLastScreenError(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        reload(robot);
        onFx(robot, () -> model.restore(a.id()));
        await(() -> model.errorProperty().get() != null);

        onFx(robot, () -> model.moveToTrash(a.id()));

        settled(() -> model.errorProperty().get() == null && model.trashedOnPage().size() == 1);
    }

    // ---- pagination ----

    @Test
    void thirtyOnePanelsMakeTwoPagesOfThirtyAndOne(FxRobot robot) throws Exception {
        for (int i = 0; i < 31; i++) {
            store.create("P" + i);
        }
        reload(robot);

        assertThat(model.pages()).isEqualTo(2);
        assertThat(model.activeOnPage()).hasSize(PanelListing.PAGE_SIZE);
        onFx(robot, () -> model.showPage(2));
        assertThat(model.activeOnPage()).hasSize(1);
    }

    @Test
    void showPageIsClampedToTheExistingPages(FxRobot robot) throws Exception {
        for (int i = 0; i < 31; i++) {
            store.create("P" + i);
        }
        reload(robot);

        onFx(robot, () -> model.showPage(99));
        assertThat(model.pageProperty().get()).isEqualTo(2);
        onFx(robot, () -> model.showPage(-4));
        assertThat(model.pageProperty().get()).isEqualTo(1);
    }

    @Test
    void whenTheLastPanelOfALaterPageIsTrashedTheModelStepsBackAPage(FxRobot robot) throws Exception {
        for (int i = 0; i < 31; i++) {
            store.create("P" + i);
        }
        reload(robot);
        onFx(robot, () -> model.showPage(2));
        String lastId = model.activeOnPage().get(0).id();

        onFx(robot, () -> model.moveToTrash(lastId));

        settled(() -> model.pageProperty().get() == 1 && model.pages() == 1);
        assertThat(model.activeOnPage()).hasSize(30);
    }

    @Test
    void theTrashHasItsOwnPagination(FxRobot robot) throws Exception {
        for (int i = 0; i < 31; i++) {
            store.moveToTrash(store.create("T" + i).id());
        }
        reload(robot);

        assertThat(model.trashPages()).isEqualTo(2);
        assertThat(model.trashedOnPage()).hasSize(30);
        onFx(robot, () -> model.showTrashPage(2));
        assertThat(model.trashedOnPage()).hasSize(1);
        assertThat(model.pageProperty().get()).isEqualTo(1);
    }

    // ---- broken files ----

    @Test
    void anUnreadableFileIsListedAsBrokenAndTheGoodPanelsStayUsable(FxRobot robot) throws Exception {
        store.create("Good");
        Files.writeString(dir.resolve("garbage.json"), "{ not json", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("future.json"), "{\"formatVersion\": 999}", StandardCharsets.UTF_8);

        reload(robot);

        assertThat(model.activeOnPage()).extracting(StoredPanel::name).containsExactly("Good");
        var broken = model.listingProperty().get().broken();
        assertThat(broken).extracting(b -> b.fileName()).containsExactly("future.json", "garbage.json");
        assertThat(broken.get(0).reason()).isEqualTo(UnreadableReason.NEWER_VERSION);
        assertThat(broken.get(1).reason()).isEqualTo(UnreadableReason.INVALID_FORMAT);
    }

    @Test
    void theListScreenShowsTheBrokenFilesSectionWithLocalisedReasons(FxRobot robot) throws Exception {
        Files.writeString(dir.resolve("garbage.json"), "{ not json", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("future.json"), "{\"formatVersion\": 999}", StandardCharsets.UTF_8);
        reload(robot);

        PanelListScreen screen = onFxValue(robot, () -> new PanelListScreen(messages, model, id -> { }));
        app.electrical.app.testing.Fx.show(robot, (javafx.scene.Parent) screen.node());

        Node section = screen.node().lookup("#brokenSection");
        assertThat(section).isNotNull();
        var lines = section.lookupAll(".error-text").stream().map(n -> ((Label) n).getText()).toList();
        assertThat(lines).anyMatch(t -> t.startsWith("garbage.json — ")
                && t.endsWith(StoreErrors.unreadable(messages, UnreadableReason.INVALID_FORMAT)));
        assertThat(lines).anyMatch(t -> t.startsWith("future.json — ")
                && t.endsWith(StoreErrors.unreadable(messages, UnreadableReason.NEWER_VERSION)));
    }

    @Test
    void withoutBrokenFilesThereIsNoBrokenSection(FxRobot robot) throws Exception {
        store.create("Good");
        reload(robot);

        PanelListScreen screen = onFxValue(robot, () -> new PanelListScreen(messages, model, id -> { }));
        app.electrical.app.testing.Fx.show(robot, (javafx.scene.Parent) screen.node());

        assertThat(screen.node().lookup("#panelListScroll")).isNotNull();
        assertThat(screen.node().lookup("#brokenSection")).isNull();
    }

    // ---- export / import of panel files ----

    private Path exportOf(FxRobot robot, StoredPanel panel, String file) throws Exception {
        Path target = dir.resolve(file);
        onFx(robot, () -> model.exportPanel(panel.id(), target));
        await(() -> Files.exists(target));
        settled(() -> true);
        return target;
    }

    @Test
    void anExportedFileRoundTripsThroughImport(FxRobot robot) throws Exception {
        StoredPanel a = store.create("Щит");
        Path file = exportOf(robot, a, "out.json");
        assertThat(PanelCodec.read(Files.readString(file)).panel()).isEqualTo(a.panel());

        onFx(robot, () -> model.importPanel(file, "(імпорт)", imported -> { }));

        settled(() -> model.activeOnPage().size() == 2);
        var names = model.activeOnPage().stream().map(StoredPanel::name).toList();
        assertThat(names).containsExactlyInAnyOrder("Щит", "Щит (імпорт)");
        var imported = model.activeOnPage().stream().filter(p -> !p.id().equals(a.id())).findFirst().orElseThrow();
        assertThat(imported.panel().content()).isEqualTo(a.panel().content());
    }

    @Test
    void importingTheSameFileTwiceNumbersTheSuffix(FxRobot robot) throws Exception {
        StoredPanel a = store.create("P");
        Path file = exportOf(robot, a, "out.json");

        onFx(robot, () -> model.importPanel(file, "imp", imported -> { }));
        settled(() -> model.activeOnPage().size() == 2);
        onFx(robot, () -> model.importPanel(file, "imp", imported -> { }));
        settled(() -> model.activeOnPage().size() == 3);

        assertThat(model.activeOnPage()).extracting(StoredPanel::name)
                .containsExactlyInAnyOrder("P", "P imp", "P imp 2");
        assertThat(model.activeOnPage()).extracting(StoredPanel::id).doesNotHaveDuplicates();
    }

    @Test
    void exportingATrashedPanelWritesItAsAnActiveOne(FxRobot robot) throws Exception {
        StoredPanel a = store.create("T");
        store.moveToTrash(a.id());
        reload(robot);

        Path file = exportOf(robot, a, "t.json");

        assertThat(PanelCodec.read(Files.readString(file)).isTrashed()).isFalse();
    }

    @Test
    void exportingAMissingPanelSetsTheScreenError(FxRobot robot) throws Exception {
        onFx(robot, () -> model.exportPanel("00000000-0000-4000-8000-0000000000aa", dir.resolve("x.json")));

        await(() -> model.errorProperty().get() != null);
        assertThat(((PanelStoreException) model.errorProperty().get()).kind())
                .isEqualTo(PanelStoreException.Kind.NOT_FOUND);
        assertThat(dir.resolve("x.json")).doesNotExist();
    }

    @Test
    void exportingIntoAMissingFolderIsAnIoErrorWithALocalisedText(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");

        onFx(robot, () -> model.exportPanel(a.id(), dir.resolve("nope").resolve("x.json")));

        await(() -> model.errorProperty().get() != null);
        assertThat(((PanelStoreException) model.errorProperty().get()).kind()).isEqualTo(PanelStoreException.Kind.IO);
        assertThat(StoreErrors.describe(messages, model.errorProperty().get())).isEqualTo(
                messages.get("errors.io.write", "detail", ((PanelStoreException) model.errorProperty().get()).detail()));
    }

    private void importFails(FxRobot robot, Path file, PanelStoreException.Kind kind) throws Exception {
        onFx(robot, () -> model.importPanel(file, "imp", imported -> { }));
        await(() -> model.errorProperty().get() != null);
        assertThat(((PanelStoreException) model.errorProperty().get()).kind()).isEqualTo(kind);
    }

    @Test
    void importingABrokenFileFailsWithTheInvalidFormatReason(FxRobot robot) throws Exception {
        Path file = dir.resolve("broken.txt");
        Files.writeString(file, "this is not a panel");

        importFails(robot, file, PanelStoreException.Kind.UNREADABLE);

        assertThat(((PanelStoreException) model.errorProperty().get()).reason()).contains(UnreadableReason.INVALID_FORMAT);
        assertThat(store.list().active()).isEmpty();
    }

    @Test
    void importingAFileFromANewerVersionFailsWithTheDistinctReason(FxRobot robot) throws Exception {
        Path file = dir.resolve("newer.json");
        Files.writeString(file, "{\"formatVersion\": 99}");

        importFails(robot, file, PanelStoreException.Kind.UNREADABLE);

        PanelStoreException failure = (PanelStoreException) model.errorProperty().get();
        assertThat(failure.reason()).contains(UnreadableReason.NEWER_VERSION);
        assertThat(StoreErrors.describe(messages, failure))
                .isEqualTo(StoreErrors.unreadable(messages, UnreadableReason.NEWER_VERSION));
    }

    @Test
    void importingAMissingFileIsAnUnreadableIoError(FxRobot robot) throws Exception {
        importFails(robot, dir.resolve("missing.json"), PanelStoreException.Kind.UNREADABLE);

        assertThat(((PanelStoreException) model.errorProperty().get()).reason()).contains(UnreadableReason.IO_ERROR);
    }

    @Test
    void importingAFileWhoseNameIsBlankIsRefusedWithTheNameViolation(FxRobot robot) throws Exception {
        Path file = dir.resolve("blank.json");
        Files.writeString(file, PanelCodec.write(new StoredPanel(new Panel(Sample.PANEL_ID, "ok", Sample.content()),
                Sample.stored("x", Sample.content()).metadata())).replaceAll("\"name\"\\s*:\\s*\"ok\"", "\"name\": \"   \""));

        importFails(robot, file, PanelStoreException.Kind.INVALID);

        assertThat(StoreErrors.describe(messages, model.errorProperty().get())).isEqualTo(messages.get("violations.name.blank"));
    }

    @Test
    void importingAPanelWithDuplicateIdsInItsContentIsRefused(FxRobot robot) throws Exception {
        var content = Sample.content();
        var twice = new app.electrical.core.model.PanelContent(content.railWidthModules(), content.inputCableSide(),
                content.outputCableSide(), content.inputCables(), content.outputCables(), content.terminalRow(),
                content.bottomTerminalRow(), java.util.List.of(content.rails().get(0), content.rails().get(0)),
                content.wires());
        Path file = dir.resolve("dup.json");
        Files.writeString(file, PanelCodec.write(Sample.stored("Dup", twice)));

        importFails(robot, file, PanelStoreException.Kind.INVALID);

        assertThat(((PanelStoreException) model.errorProperty().get()).violations())
                .extracting(v -> v.code()).contains("id.duplicate");
    }

    // ---- kept editor sessions ----

    @Test
    void aKeptSessionIsReturnedOnceForItsPanelOnly() {
        EditorSession session = new EditorSession(Sample.content(), false);
        model.keep("a", session);

        assertThat(model.takeKept("b")).isNull();
        assertThat(model.takeKept("a")).isSameAs(session);
        assertThat(model.takeKept("a")).isNull();
    }

    @Test
    void keepingASecondSessionReplacesTheFirst() {
        EditorSession first = new EditorSession(Sample.content(), false);
        EditorSession second = new EditorSession(Sample.content(), false);
        model.keep("a", first);
        model.keep("b", second);

        assertThat(model.takeKept("a")).isNull();
        assertThat(model.takeKept("b")).isSameAs(second);
    }

    @Test
    void trashingAPanelDropsItsKeptSession(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        model.keep(a.id(), new EditorSession(Sample.content(), false));

        onFx(robot, () -> model.moveToTrash(a.id()));
        settled(() -> model.trashedOnPage().size() == 1);

        assertThat(model.takeKept(a.id())).isNull();
    }

    @Test
    void aFailedTrashKeepsTheSession(FxRobot robot) throws Exception {
        EditorSession session = new EditorSession(Sample.content(), false);
        String missing = "00000000-0000-4000-8000-0000000000aa";
        model.keep(missing, session);

        onFx(robot, () -> model.moveToTrash(missing));
        await(() -> model.errorProperty().get() != null);

        assertThat(model.takeKept(missing)).isSameAs(session);
    }

    // ---- load / save ----

    @Test
    void loadMapsAPanelOnTheWorkerAndReportsOnTheFxThread(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        AtomicReference<String> name = new AtomicReference<>();

        onFx(robot, () -> model.load(a.id(), StoredPanel::name, name::set, f -> { }));

        await(() -> name.get() != null);
        assertThat(name.get()).isEqualTo("A");
    }

    @Test
    void loadingAMissingPanelFails(FxRobot robot) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();

        onFx(robot, () -> model.load("00000000-0000-4000-8000-0000000000aa", StoredPanel::name, n -> { },
                failure::set));

        await(() -> failure.get() != null);
        assertThat(((PanelStoreException) failure.get()).kind()).isEqualTo(PanelStoreException.Kind.NOT_FOUND);
    }

    @Test
    void savingContentWarnsAboutShortCircuitsButStillSaves(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        AtomicReference<app.electrical.core.storage.SaveResult> saved = new AtomicReference<>();

        onFx(robot, () -> model.saveContent(a.id(), Sample.shortCircuit(), saved::set, f -> { }));

        await(() -> saved.get() != null);
        assertThat(saved.get().shortCircuits()).isNotEmpty();
        assertThat(store.load(a.id()).panel().content()).isEqualTo(Sample.shortCircuit());
    }

    @Test
    void savingInvalidContentIsRefusedAndNothingIsWritten(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        var content = Sample.content();
        var noCables = new app.electrical.core.model.PanelContent(content.railWidthModules(), content.inputCableSide(),
                content.outputCableSide(), java.util.List.of(), content.outputCables(), content.terminalRow(),
                content.bottomTerminalRow(), content.rails(), java.util.List.of());
        AtomicReference<Throwable> failure = new AtomicReference<>();

        onFx(robot, () -> model.saveContent(a.id(), noCables, r -> { }, failure::set));

        await(() -> failure.get() != null);
        assertThat(((PanelStoreException) failure.get()).kind()).isEqualTo(PanelStoreException.Kind.INVALID);
        assertThat(store.load(a.id()).panel().content()).isEqualTo(a.panel().content());
    }

    // ---- helpers ----

    private static <T> T onFxValue(FxRobot robot, Supplier<T> supplier) {
        AtomicReference<T> value = new AtomicReference<>();
        onFx(robot, () -> value.set(supplier.get()));
        return value.get();
    }

    @Test
    void hasKeptIsTrueOnlyWhileASessionIsKept() {
        assertThat(model.hasKept()).isFalse();

        model.keep("a", new EditorSession(Sample.content(), false));
        assertThat(model.hasKept()).isTrue();

        model.takeKept("a");
        assertThat(model.hasKept()).isFalse();
    }

    @Test
    void takingTheKeptSessionOfAnotherPanelLeavesItKept() {
        model.keep("a", new EditorSession(Sample.content(), false));

        model.takeKept("b");

        assertThat(model.hasKept()).isTrue();
    }

    // ---- bulk import / export ----

    @Test
    void exportAllWritesABundleOfTheActivePanelsOnly(FxRobot robot) throws Exception {
        store.create("A");
        store.create("B");
        StoredPanel gone = store.create("Gone");
        store.moveToTrash(gone.id());
        reload(robot);
        Path target = dir.resolve("all.zip");

        onFx(robot, () -> model.exportAll(target));

        await(() -> Files.exists(target) && !model.busyProperty().get());
        try (var zip = new java.util.zip.ZipFile(target.toFile())) {
            assertThat(zip.stream().map(java.util.zip.ZipEntry::getName)).containsExactlyInAnyOrder("A.json", "B.json");
        }
        assertThat(model.errorProperty().get()).isNull();
    }

    @Test
    void exportAllIntoAMissingFolderSetsTheScreenError(FxRobot robot) throws Exception {
        store.create("A");

        onFx(robot, () -> model.exportAll(dir.resolve("nope").resolve("all.zip")));

        await(() -> model.errorProperty().get() != null);
        assertThat(((PanelStoreException) model.errorProperty().get()).kind()).isEqualTo(PanelStoreException.Kind.IO);
    }

    @Test
    void importAllImportsFilesAndBundlesReloadsTheListAndReportsEveryItem(FxRobot robot) throws Exception {
        StoredPanel a = store.create("Щит");
        Path single = exportOf(robot, a, "one.json");
        Path bundle = dir.resolve("all.zip");
        store.exportAllTo(bundle);
        Path bad = dir.resolve("bad.json");
        Files.writeString(bad, "nonsense");
        AtomicReference<java.util.List<app.electrical.core.storage.ImportItem>> done = new AtomicReference<>();

        onFx(robot, () -> model.importAll(java.util.List.of(single, bad, bundle), "(імпорт)", done::set));

        await(() -> done.get() != null);
        assertThat(done.get()).hasSize(3);
        assertThat(done.get().get(0).imported().orElseThrow().name()).isEqualTo("Щит (імпорт)");
        assertThat(done.get().get(1).failure()).isPresent();
        assertThat(done.get().get(2).imported().orElseThrow().name()).isEqualTo("Щит (імпорт) 2");
        settled(() -> model.activeOnPage().size() == 3);
        assertThat(model.errorProperty().get()).isNull();
    }

    @Test
    void importAllOfAViolatingArchiveReportsOneFailureAndAddsNothing(FxRobot robot) throws Exception {
        Path archive = dir.resolve("empty.zip");
        try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(archive))) {
            out.putNextEntry(new java.util.zip.ZipEntry("readme.txt"));
            out.write(1);
            out.closeEntry();
        }
        AtomicReference<java.util.List<app.electrical.core.storage.ImportItem>> done = new AtomicReference<>();

        onFx(robot, () -> model.importAll(java.util.List.of(archive), "imp", done::set));

        await(() -> done.get() != null);
        assertThat(done.get()).hasSize(1);
        assertThat(done.get().get(0).failure()).isPresent();
        settled(() -> true);
        assertThat(model.activeOnPage()).isEmpty();
    }
}
