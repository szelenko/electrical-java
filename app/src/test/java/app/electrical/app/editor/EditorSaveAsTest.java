package app.electrical.app.editor;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static app.electrical.app.testing.Fx.present;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.testing.Sample;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.RailCommands;
import app.electrical.core.format.PanelCodec;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.PanelStore;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/**
 * The editor's Save / Save as actions (the File menu items call them) against a real store: the copy holds the current
 * content incl. unsaved edits and a pending field edit, the editor switches to the copy, the original keeps its last
 * saved state, violations refuse, the short-circuit notice is left for the copy, read-only disables both.
 */
@ExtendWith(ApplicationExtension.class)
class EditorSaveAsTest {

    @TempDir
    Path dir;

    private final Messages messages = new Messages();
    private final Background background = new Background();
    private final List<String> opened = new ArrayList<>();
    private Stage stage;
    private PanelStore store;
    private PanelsModel panels;
    private EditorScreen screen;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void open() throws Exception {
        store = PanelStore.open(dir.resolve("data"));
        panels = new PanelsModel(store, background);
    }

    @AfterEach
    void close() {
        background.shutdown();
        store.close();
    }

    private void showEditor(FxRobot robot, String id) throws Exception {
        onFx(robot, () -> {
            screen = new EditorScreen(messages, panels, background, id, () -> { }, opened::add, null, null, null, null);
            stage.setScene(new Scene((javafx.scene.Parent) screen.node(), 1200, 800));
            stage.show();
        });
        await(() -> present(robot, "#schematicView") || present(robot, "#errorMessage"));
        await(() -> model() != null);
    }

    private EditorModel model() {
        return (EditorModel) read(screen, "model");
    }

    private static Object read(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void addRail(FxRobot robot) {
        onFx(robot, () -> model().run(RailCommands.addRail(UUID.randomUUID().toString()), "editor.history.addRail"));
    }

    /** Opens the Save as dialog without blocking the test thread (the dialog runs a nested event loop). */
    private void startSaveAs(FxRobot robot) throws Exception {
        Platform.runLater(screen::saveAs);
        await(() -> present(robot, "#nameField") || present(robot, "#editorNotice")
                && robot.lookup("#editorNotice").query().isVisible());
    }

    private void submitName(FxRobot robot, String name) {
        onFx(robot, () -> robot.lookup("#nameField").queryAs(TextField.class).setText(name));
        robot.clickOn("#nameSubmit");
    }

    private StoredPanel stored(String name, PanelContent content) throws Exception {
        StoredPanel panel = new StoredPanel(new Panel(UUID.randomUUID().toString(), name, content),
                PanelMetadata.created(Instant.parse("2026-11-27T10:00:00Z")));
        Files.writeString(store.directory().resolve(panel.id() + ".json"), PanelCodec.write(panel),
                StandardCharsets.UTF_8);
        return panel;
    }

    private static PanelContent withRailWidth(PanelContent c, int width) {
        return new PanelContent(width, c.inputCableSide(), c.outputCableSide(), c.inputCables(), c.outputCables(),
                c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    private TextField cableMarkField(FxRobot robot) {
        String label = messages.get("props.cable.mark");
        return robot.lookup("#properties").lookup(".text-field").queryAllAs(TextField.class).stream()
                .filter(f -> label.equals(f.getPromptText())).findFirst().orElseThrow();
    }

    // ---- enabled state ----

    @Test
    void saveIsEnabledOnlyForUnsavedChangesAndSaveAsForAnyEditablePanel(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        showEditor(robot, a.id());

        assertThat(screen.canSaveProperty().get()).as("a clean panel has nothing to save").isFalse();
        assertThat(screen.canSaveAsProperty().get()).isTrue();

        addRail(robot);
        assertThat(screen.canSaveProperty().get()).isTrue();

        onFx(robot, screen::save);
        await(() -> !screen.canSaveProperty().get());
        assertThat(store.load(a.id()).panel().content().rails()).hasSize(1);
    }

    @Test
    void aTrashedPanelIsReadOnlyAndNeitherSaveNorSaveAsDoesAnything(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        store.moveToTrash(a.id());
        showEditor(robot, a.id());

        assertThat(screen.canSaveProperty().get()).isFalse();
        assertThat(screen.canSaveAsProperty().get()).isFalse();
        onFx(robot, screen::save);
        onFx(robot, screen::saveAs);

        assertThat(present(robot, "#nameField")).isFalse();
        assertThat(opened).isEmpty();
        assertThat(store.list().active()).isEmpty();
    }

    // ---- save as ----

    @Test
    void saveAsCopiesTheUnsavedContentOpensTheCopyAndKeepsTheOriginalAsSaved(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        showEditor(robot, a.id());
        addRail(robot);

        startSaveAs(robot);
        assertThat(robot.lookup("#nameField").queryAs(TextField.class).getText())
                .as("the dialog proposes a copy name").isEqualTo(messages.get("panels.duplicateName", "name", "A"));
        submitName(robot, "  Копія ");
        await(() -> !opened.isEmpty());

        StoredPanel copy = store.load(opened.get(0));
        assertThat(copy.name()).isEqualTo("Копія");
        assertThat(copy.id()).isNotEqualTo(a.id());
        assertThat(copy.panel().content().rails()).as("the unsaved rail is in the copy").hasSize(1);
        assertThat(store.load(a.id()).panel().content().rails()).as("the original keeps its last saved state")
                .isEmpty();
        PanelsModel.Notice notice = panels.takeNotice(copy.id());
        assertThat(notice.text()).isEqualTo(messages.get("panels.view.saved"));
        assertThat(notice.error()).isFalse();
    }

    @Test
    void afterSaveAsLeavingTheOriginalEditorAsksNothingEvenThoughItHasUnsavedChanges(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        showEditor(robot, a.id());
        addRail(robot);
        startSaveAs(robot);
        submitName(robot, "Копія");
        await(() -> !opened.isEmpty());
        boolean[] leave = new boolean[1];

        onFx(robot, () -> leave[0] = screen.confirmLeave());

        assertThat(leave[0]).isTrue();
    }

    @Test
    void saveAsIncludesAFieldValueThatWasTypedButNotCommitted(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        showEditor(robot, a.id());
        String cable = model().content().inputCables().get(0).id();
        onFx(robot, () -> model().select(new ItemRef(ItemRef.Kind.INPUT_CABLE, cable)));
        await(() -> present(robot, "#properties") && !robot.lookup("#properties").lookup(".text-field")
                .queryAllAs(TextField.class).isEmpty());
        TextField field = cableMarkField(robot);
        onFx(robot, () -> {
            field.requestFocus();
            field.setText("Ввід 7");
        });
        assertThat(model().content().inputCables().get(0).label()).as("not committed yet").isNotEqualTo("Ввід 7");

        startSaveAs(robot);
        submitName(robot, "Копія");
        await(() -> !opened.isEmpty());

        assertThat(store.load(opened.get(0)).panel().content().inputCables().get(0).label()).isEqualTo("Ввід 7");
        assertThat(store.load(a.id()).panel().content().inputCables().get(0).label())
                .isNotEqualTo("Ввід 7");
    }

    @Test
    void saveCommitsATypedFieldValueBeforeSaving(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        showEditor(robot, a.id());
        String cable = model().content().inputCables().get(0).id();
        onFx(robot, () -> model().select(new ItemRef(ItemRef.Kind.INPUT_CABLE, cable)));
        await(() -> present(robot, "#properties") && !robot.lookup("#properties").lookup(".text-field")
                .queryAllAs(TextField.class).isEmpty());
        TextField field = cableMarkField(robot);
        onFx(robot, () -> {
            field.requestFocus();
            field.setText("Ввід 8");
        });

        onFx(robot, screen::save);

        await(() -> "Ввід 8".equals(readLabel(a.id())));
    }

    private String readLabel(String id) {
        try {
            return store.load(id).panel().content().inputCables().get(0).label();
        } catch (Exception e) {
            return null;
        }
    }

    @Test
    void saveAsKeepsTheDialogOpenWhenTheNameIsTaken(FxRobot robot) throws Exception {
        StoredPanel a = store.create("A");
        store.create("Зайнято");
        showEditor(robot, a.id());

        startSaveAs(robot);
        submitName(robot, "зайнято");

        await(() -> present(robot, "#nameError") && robot.lookup("#nameError").query().isVisible());
        assertThat(opened).isEmpty();
        assertThat(store.list().active()).hasSize(2);
        onFx(robot, () -> robot.lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> messages.get("common.cancel").equals(b.getText())).findFirst().orElseThrow().fire());
    }

    @Test
    void saveAsIsRefusedWhileTheContentHasViolations(FxRobot robot) throws Exception {
        StoredPanel invalid = stored("Помилка", withRailWidth(Sample.content(), 61));
        showEditor(robot, invalid.id());

        Platform.runLater(screen::saveAs);

        await(() -> model().noticeProperty().get() != null);
        assertThat(model().noticeProperty().get().text()).isEqualTo(messages.get("editor.saveRefused"));
        assertThat(model().noticeProperty().get().error()).isTrue();
        assertThat(present(robot, "#nameField")).as("no name is asked for").isFalse();
        assertThat(opened).isEmpty();
        assertThat(store.list().active()).extracting(StoredPanel::name).containsExactly("Помилка");
    }

    @Test
    void aShortCircuitIsSavedInTheCopyWithTheWarningNotice(FxRobot robot) throws Exception {
        StoredPanel shorted = stored("КЗ", Sample.shortCircuit());
        showEditor(robot, shorted.id());

        startSaveAs(robot);
        submitName(robot, "КЗ копія");
        await(() -> !opened.isEmpty());

        assertThat(store.load(opened.get(0)).panel().content().wires()).hasSize(Sample.shortCircuit().wires().size());
        PanelsModel.Notice notice = panels.takeNotice(opened.get(0));
        assertThat(notice.text()).isEqualTo(messages.get("panels.view.savedWithShortCircuits", "n", 1));
        assertThat(notice.error()).isTrue();
    }
}
