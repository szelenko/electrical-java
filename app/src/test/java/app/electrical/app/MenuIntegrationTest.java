package app.electrical.app;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static app.electrical.app.testing.Fx.present;
import static app.electrical.app.testing.Fx.text;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.testing.Fx;
import app.electrical.app.testing.Menus;
import app.electrical.core.format.PanelCodec;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.PanelStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

/**
 * The menu bar in the whole application over a seeded storage (two active panels, two in the trash): File items per
 * screen, accelerators, the leave confirmation of a dirty editor, Save as, Empty trash, About, the language switch,
 * and the controls that moved into the menu are gone from the screens.
 */
@ExtendWith(ApplicationExtension.class)
class MenuIntegrationTest {

    private static final String SHORTCUT_NOTE = "the shortcut modifier is Ctrl (Cmd on macOS)";
    private static final KeyCode SHORTCUT = System.getProperty("os.name", "").toLowerCase().contains("mac")
            ? KeyCode.META : KeyCode.CONTROL;

    private final Messages messages = new Messages();
    private String previousData;
    private Path data;

    @Start
    void start(Stage stage) throws Exception {
        previousData = System.getProperty("electrical.data.dir");
        Path base = Path.of(previousData);
        Files.createDirectories(base);
        data = Files.createTempDirectory(base, "menus");
        System.setProperty("electrical.data.dir", data.toString());
        try (PanelStore store = PanelStore.open(data)) {
            store.create("Щит 1");
            store.create("Щит 2");
            StoredPanel old1 = store.create("Старий 1");
            StoredPanel old2 = store.create("Старий 2");
            store.moveToTrash(old1.id());
            store.moveToTrash(old2.id());
        }
        // no network from the tests: the silent update check at startup is off
        Files.writeString(data.resolve("settings.properties"), "updates.autoCheck=false\n");
        new ElectricalApp().start(stage);
    }

    @AfterEach
    void restore() {
        Fx.restoreProperty("electrical.data.dir", previousData);
    }

    // ---- helpers ----

    private void ready(FxRobot robot) throws Exception {
        await(() -> present(robot, "#menuBar") && present(robot, "#panelListScreen")
                && !robot.lookup(".panel-name").queryAllAs(Node.class).isEmpty());
    }

    private void press(FxRobot robot, KeyCode... keys) {
        robot.press(keys);
        for (int i = keys.length - 1; i >= 0; i--) {
            robot.release(keys[i]);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void toTrash(FxRobot robot) throws Exception {
        Menus.fire(robot, "menuFileTrash");
        await(() -> present(robot, "#trashScreen") && present(robot, "#restoreButton"));
    }

    private void openPanel(FxRobot robot, String name) throws Exception {
        Hyperlink link = robot.lookup(".panel-name").queryAllAs(Hyperlink.class).stream()
                .filter(h -> name.equals(h.getText())).findFirst().orElseThrow();
        robot.clickOn(link);
        await(() -> present(robot, "#schematicView"));
    }

    private void makeDirty(FxRobot robot) throws Exception {
        robot.clickOn("#addRailButton");
        await(() -> !Menus.disabled(robot, "menuFileSave"));
    }

    private Button dialogButton(FxRobot robot, String text) {
        return robot.lookup(".dialog-pane").lookup(".button").queryAllAs(Button.class).stream()
                .filter(b -> text.equals(b.getText())).findFirst().orElse(null);
    }

    private void clickDialogButton(FxRobot robot, String text) throws Exception {
        await(() -> dialogButton(robot, text) != null);
        robot.clickOn(dialogButton(robot, text));
    }

    private List<Path> panelFiles() throws IOException {
        try (Stream<Path> files = Files.list(data)) {
            return files.filter(f -> f.getFileName().toString().matches("[0-9a-f-]{36}\\.json")).toList();
        }
    }

    // ---- structure on the real screens ----

    @Test
    void theFileMenuFollowsTheScreenListTrashEditor(FxRobot robot) throws Exception {
        ready(robot);
        assertThat(Menus.ids(robot, "menuFile")).containsExactly("menuFileNew", "menuFileImport", "menuFileBackup",
                "menuFileTrash", "menuFileExit");

        toTrash(robot);
        assertThat(Menus.ids(robot, "menuFile")).containsExactly("menuFileNew", "menuFileImport", "menuFileBackup",
                "menuFilePanels", "menuFileExit");

        Menus.fire(robot, "menuFilePanels");
        await(() -> present(robot, "#panelListScreen") && !robot.lookup(".panel-name").queryAllAs(Node.class).isEmpty());
        openPanel(robot, "Щит 1");
        assertThat(Menus.ids(robot, "menuFile")).containsExactly("menuFileNew", "menuFileSave", "menuFileSaveAs",
                "menuFileImport", "menuFileBackup", "menuFileTrash", "menuFileExit");
    }

    @Test
    void exportAllIsEnabledWithPanelsAndTheTrashItemLeadsToTheTrash(FxRobot robot) throws Exception {
        ready(robot);

        assertThat(Menus.disabled(robot, "menuFileBackupExport")).isFalse();
        assertThat(Menus.disabled(robot, "menuFileBackupRestore")).isFalse();
        toTrash(robot);
        assertThat(robot.lookup(".panel-name").queryAllAs(Node.class)).hasSize(2);
    }

    @Test
    void theControlsThatMovedIntoTheMenuAreGoneFromEveryScreen(FxRobot robot) throws Exception {
        List<String> gone = List.of("#navigation", "#navTrash", "#navPanels", "#languageBox", "#helpButton",
                "#versionLine", "#createButton", "#importButton", "#exportAllButton", "#saveButton",
                "#appearanceMenu", "#updateMenu", "#updateCheck", "#updateAuto");
        ready(robot);
        assertThat(gone).filteredOn(id -> present(robot, id)).as("list screen").isEmpty();

        toTrash(robot);
        assertThat(gone).filteredOn(id -> present(robot, id)).as("trash screen").isEmpty();

        Menus.fire(robot, "menuFilePanels");
        await(() -> present(robot, "#panelListScreen") && !robot.lookup(".panel-name").queryAllAs(Node.class).isEmpty());
        openPanel(robot, "Щит 1");
        assertThat(gone).filteredOn(id -> present(robot, id)).as("editor screen").isEmpty();
    }

    @Test
    void noButtonOfTheWindowCarriesTheTextsOfTheRemovedControls(FxRobot robot) throws Exception {
        ready(robot);
        List<String> texts = robot.lookup(".button").queryAllAs(Button.class).stream().map(Button::getText).toList();

        assertThat(texts).doesNotContain(messages.get("panels.home.create"), messages.get("panels.import"));
    }

    // ---- accelerators ----

    @Test
    void controlNOpensTheNameDialogOnTheList(FxRobot robot) throws Exception {
        ready(robot);

        press(robot, SHORTCUT, KeyCode.N);

        await(() -> present(robot, "#nameField"));
        assertThat(SHORTCUT_NOTE).isNotEmpty();
        clickDialogButton(robot, messages.get("common.cancel"));
        await(() -> !present(robot, "#nameField"));
    }

    @Test
    void controlNCreatesAPanelAndOpensItInTheEditor(FxRobot robot) throws Exception {
        ready(robot);

        press(robot, SHORTCUT, KeyCode.N);
        await(() -> present(robot, "#nameField"));
        onFx(robot, () -> robot.lookup("#nameField").queryAs(TextField.class).setText("Новий"));
        robot.clickOn("#nameSubmit");

        await(() -> present(robot, "#editorPanelName"));
        assertThat(text(robot, "#editorPanelName")).isEqualTo("Новий");
        assertThat(panelFiles()).hasSize(5);
    }

    @Test
    void saveIsDisabledOnACleanPanelAndControlSSavesAnEditedOne(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        assertThat(Menus.disabled(robot, "menuFileSave")).isTrue();
        assertThat(Menus.disabled(robot, "menuFileSaveAs")).isFalse();

        makeDirty(robot);
        press(robot, SHORTCUT, KeyCode.S);

        await(() -> Menus.disabled(robot, "menuFileSave"));
        await(() -> savedRails("Щит 1") == 1);
    }

    private int savedRails(String name) {
        try {
            for (Path file : panelFiles()) {
                StoredPanel panel = PanelCodec.read(Files.readString(file));
                if (name.equals(panel.name())) {
                    return panel.panel().content().rails().size();
                }
            }
        } catch (Exception e) {
            // a file that is being replaced: not saved yet
        }
        return -1;
    }

    private boolean settingsContain(String text) {
        try {
            return Files.readString(data.resolve("settings.properties")).toLowerCase().contains(text);
        } catch (IOException e) {
            return false;
        }
    }

    @Test
    void controlShiftSOpensSaveAsAndTheEditorSwitchesToTheCopy(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        makeDirty(robot);
        int before = panelFiles().size();

        press(robot, SHORTCUT, KeyCode.SHIFT, KeyCode.S);
        await(() -> present(robot, "#nameField"));
        assertThat(robot.lookup("#nameField").queryAs(TextField.class).getText())
                .isEqualTo(messages.get("panels.duplicateName", "name", "Щит 1"));
        onFx(robot, () -> robot.lookup("#nameField").queryAs(TextField.class).setText("Щит 1 бета"));
        robot.clickOn("#nameSubmit");

        await(() -> "Щит 1 бета".equals(robot.lookup("#editorPanelName").queryLabeled().getText()));
        assertThat(panelFiles()).hasSize(before + 1);
        assertThat(Menus.disabled(robot, "menuFileSave")).as("the copy is saved: nothing to save").isTrue();
        await(() -> present(robot, "#editorNotice") && robot.lookup("#editorNotice").query().isVisible());
        assertThat(text(robot, "#editorNotice")).isEqualTo(messages.get("panels.view.saved"));
    }

    // ---- confirmation before leaving a dirty editor ----

    @Test
    void trashFromADirtyEditorAsksFirstAndStayKeepsTheEditor(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        makeDirty(robot);

        Menus.fire(robot, "menuFileTrash");
        clickDialogButton(robot, messages.get("editor.stay"));

        await(() -> dialogButton(robot, messages.get("editor.stay")) == null);
        assertThat(present(robot, "#schematicView")).isTrue();
        assertThat(present(robot, "#trashScreen")).isFalse();
    }

    @Test
    void trashFromADirtyEditorLeavesAfterConfirming(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        makeDirty(robot);

        Menus.fire(robot, "menuFileTrash");
        clickDialogButton(robot, messages.get("editor.leave"));

        await(() -> present(robot, "#trashScreen"));
    }

    @Test
    void newPanelFromADirtyEditorAsksBeforeTheNameDialog(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        makeDirty(robot);

        Menus.fire(robot, "menuFileNew");
        clickDialogButton(robot, messages.get("editor.stay"));

        await(() -> dialogButton(robot, messages.get("editor.stay")) == null);
        assertThat(present(robot, "#nameField")).as("declining the confirmation never reaches the name dialog")
                .isFalse();
        assertThat(present(robot, "#schematicView")).isTrue();
    }

    @Test
    void newPanelFromADirtyEditorContinuesToTheNameDialogAfterConfirming(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        makeDirty(robot);

        Menus.fire(robot, "menuFileNew");
        clickDialogButton(robot, messages.get("editor.leave"));

        await(() -> present(robot, "#nameField"));
        clickDialogButton(robot, messages.get("common.cancel"));
    }

    @Test
    void importFromADirtyEditorAsksBeforeTheFileChooserAndStayAbortsIt(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");
        makeDirty(robot);

        Menus.fire(robot, "menuFileImport");
        clickDialogButton(robot, messages.get("editor.stay"));

        await(() -> dialogButton(robot, messages.get("editor.stay")) == null);
        assertThat(present(robot, "#schematicView")).isTrue();
        assertThat(Menus.disabled(robot, "menuFileSave")).as("the unsaved change is still there").isFalse();
    }

    @Test
    void aCleanEditorIsLeftThroughTheMenuWithoutAnyQuestion(FxRobot robot) throws Exception {
        ready(robot);
        openPanel(robot, "Щит 1");

        Menus.fire(robot, "menuFileTrash");

        await(() -> present(robot, "#trashScreen"));
    }

    // ---- empty trash ----

    @Test
    void emptyTrashAsksWithCancelAsTheDefaultAndShowsTheCount(FxRobot robot) throws Exception {
        ready(robot);
        toTrash(robot);
        assertThat(robot.lookup("#emptyTrashButton").queryAs(Button.class).isDisabled()).isFalse();

        robot.clickOn("#emptyTrashButton");

        await(() -> present(robot, "#emptyTrashDialog"));
        DialogPane pane = robot.lookup("#emptyTrashDialog").queryAs(DialogPane.class);
        assertThat(pane.getContentText()).isEqualTo(messages.get("panels.trash.empty.confirm", "n", 2));
        Button cancel = dialogButton(robot, messages.get("common.cancel"));
        Button delete = dialogButton(robot, messages.get("panels.trash.empty.confirmAction"));
        assertThat(cancel.isDefaultButton()).isTrue();
        assertThat(delete.isDefaultButton()).isFalse();
        robot.clickOn(cancel);
        await(() -> !present(robot, "#emptyTrashDialog"));
    }

    @Test
    void cancellingTheEmptyTrashDialogKeepsEveryTrashedPanel(FxRobot robot) throws Exception {
        ready(robot);
        toTrash(robot);
        robot.clickOn("#emptyTrashButton");
        await(() -> present(robot, "#emptyTrashDialog"));

        clickDialogButton(robot, messages.get("common.cancel"));

        await(() -> !present(robot, "#emptyTrashDialog"));
        assertThat(robot.lookup(".panel-name").queryAllAs(Node.class)).hasSize(2);
        assertThat(panelFiles()).hasSize(4);
    }

    @Test
    void confirmingEmptyTrashDeletesAllTrashedPanelsAndDisablesTheButton(FxRobot robot) throws Exception {
        ready(robot);
        toTrash(robot);
        robot.clickOn("#emptyTrashButton");
        await(() -> present(robot, "#emptyTrashDialog"));

        clickDialogButton(robot, messages.get("panels.trash.empty.confirmAction"));

        await(() -> present(robot, "#emptyMessage"));
        assertThat(text(robot, "#emptyMessage")).isEqualTo(messages.get("panels.trash.empty"));
        await(() -> robot.lookup("#emptyTrashButton").queryAs(Button.class).isDisabled());
        assertThat(panelFiles()).as("only the two active panels remain").hasSize(2);
        Menus.fire(robot, "menuFilePanels");
        await(() -> present(robot, "#panelListScreen") && !robot.lookup(".panel-name").queryAllAs(Node.class).isEmpty());
        assertThat(robot.lookup(".panel-name").queryAllAs(Hyperlink.class)).extracting(Hyperlink::getText)
                .containsExactlyInAnyOrder("Щит 1", "Щит 2");
    }

    @Test
    void theEmptyTrashButtonIsOnlyOnTheTrashScreen(FxRobot robot) throws Exception {
        ready(robot);

        assertThat(present(robot, "#emptyTrashButton")).isFalse();
    }

    // ---- About, language, settings ----

    @Test
    void aboutShowsNameVersionLicenceAndRepository(FxRobot robot) throws Exception {
        ready(robot);

        Menus.fire(robot, "menuHelpAbout");

        await(() -> present(robot, "#aboutDialog"));
        assertThat(text(robot, "#aboutName")).isEqualTo(messages.get("app.title"));
        AppVersion version = AppVersion.load();
        String expected = version.version().isEmpty() ? messages.get("about.versionUnknown")
                : version.commit().isEmpty() ? messages.get("footer.version", "version", version.version())
                : messages.get("footer.versionCommit", "version", version.version(), "commit", version.commit());
        assertThat(text(robot, "#aboutVersion")).isEqualTo(expected);
        assertThat(text(robot, "#aboutLicence")).isEqualTo(messages.get("about.licence"));
        assertThat(text(robot, "#aboutRepository")).isEqualTo(AboutDialog.REPOSITORY);
        clickDialogButton(robot, messages.get("common.close"));
        await(() -> !present(robot, "#aboutDialog"));
    }

    @Test
    void switchingTheLanguageRebuildsTheMenuTextsAndKeepsTheScreen(FxRobot robot) throws Exception {
        ready(robot);
        toTrash(robot);
        assertThat(Menus.bar(robot).getMenus().get(0).getText()).isEqualTo("_Файл");

        Menus.fire(robot, "language-en");

        await(() -> "_File".equals(Menus.bar(robot).getMenus().get(0).getText()));
        assertThat(Menus.bar(robot).getMenus()).extracting(m -> m.getText())
                .containsExactly("_File", "_Settings", "_Help");
        assertThat(Menus.item(robot, "menuFilePanels").getText()).isEqualTo("_My panels");
        assertThat(Menus.ids(robot, "menuFile")).as("still the trash File menu").contains("menuFilePanels")
                .doesNotContain("menuFileTrash");
        assertThat(present(robot, "#trashScreen")).isTrue();
        assertThat(((javafx.scene.control.RadioMenuItem) Menus.item(robot, "language-en")).isSelected()).isTrue();
        assertThat(text(robot, "#emptyTrashButton")).isEqualTo("Empty trash");
    }

    @Test
    void theAutoUpdateItemShowsTheStoredSettingAndWritesTheChange(FxRobot robot) throws Exception {
        ready(robot);
        javafx.scene.control.CheckMenuItem item = (javafx.scene.control.CheckMenuItem) Menus.item(robot,
                "menuSettingsAutoUpdate");
        assertThat(item.isSelected()).as("the settings file says autoCheck=false").isFalse();

        onFx(robot, () -> item.setSelected(true));

        await(() -> settingsContain("updates.autocheck=true"));
    }

    @Test
    void theAutoUpdateItemSurvivesALanguageSwitch(FxRobot robot) throws Exception {
        ready(robot);
        onFx(robot, () -> ((javafx.scene.control.CheckMenuItem) Menus.item(robot, "menuSettingsAutoUpdate"))
                .setSelected(true));

        Menus.fire(robot, "language-en");
        await(() -> "_File".equals(Menus.bar(robot).getMenus().get(0).getText()));

        assertThat(((javafx.scene.control.CheckMenuItem) Menus.item(robot, "menuSettingsAutoUpdate")).isSelected())
                .isTrue();
    }

    @Test
    void theAppearanceItemsStillSwitchTheMode(FxRobot robot) throws Exception {
        ready(robot);

        Menus.fire(robot, "mode-dark");

        await(() -> settingsContain("theme.mode=dark"));
    }
}
