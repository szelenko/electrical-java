package app.electrical.app;

import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.ThemeChoice;
import app.electrical.app.testing.Sample;
import app.electrical.app.update.UpdateFlow;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.PanelListing;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

/**
 * The menu bar on its own (no storage): which File items each screen has, their enabled state (busy, no panels,
 * storage not ready, nothing to save), accelerators that really fire the actions, and the settings / help items.
 */
@ExtendWith(ApplicationExtension.class)
class AppMenusTest {

    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");

    private final Messages messages = new Messages();
    private final BooleanProperty autoUpdate = new SimpleBooleanProperty(true);
    private final ObjectProperty<ThemeChoice> theme = new SimpleObjectProperty<>(ThemeChoice.DEFAULT);
    private final SimpleBooleanProperty busy = new SimpleBooleanProperty(false);
    private final ObjectProperty<PanelListing> listing = new SimpleObjectProperty<>(empty());
    private Stage stage;
    private AppMenus menus;
    private MenuBar bar;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    private static PanelListing empty() {
        return new PanelListing(List.of(), List.of(), List.of());
    }

    private static PanelListing withActive() {
        StoredPanel panel = Sample.stored("A", Sample.content());
        return new PanelListing(List.of(panel), List.of(), List.of());
    }

    /** Counts of every action the File context can run. */
    private static final class Calls {
        final AtomicInteger created = new AtomicInteger();
        final AtomicInteger imported = new AtomicInteger();
        final AtomicInteger exported = new AtomicInteger();
        final AtomicInteger restored = new AtomicInteger();
        final AtomicInteger navigated = new AtomicInteger();
        final AtomicInteger exited = new AtomicInteger();
    }

    private final Calls calls = new Calls();

    private AppMenus.FileContext context(Destination destination, boolean ready) {
        return new AppMenus.FileContext(destination, ready, ready ? listing : null, ready ? busy : null, null,
                calls.created::incrementAndGet, calls.imported::incrementAndGet, calls.exported::incrementAndGet,
                calls.restored::incrementAndGet, calls.navigated::incrementAndGet, calls.exited::incrementAndGet);
    }

    private void build(FxRobot robot, Destination destination, boolean ready) {
        onFx(robot, () -> {
            menus = new AppMenus(messages, new Appearance(theme), new UpdateFlow(messages, null, new Background(),
                    autoUpdate, new SimpleLongProperty(0), ""), autoUpdate, new Documentation(null, new Background()),
                    () -> stage);
            bar = menus.build();
            bar.setUseSystemMenuBar(false);
            menus.showFile(context(destination, ready));
            stage.setScene(new Scene(new BorderPane(null, bar, null, null, null), 600, 300));
            stage.show();
        });
    }

    private void show(FxRobot robot, Destination destination, boolean ready) {
        onFx(robot, () -> menus.showFile(context(destination, ready)));
    }

    private Menu menu(String id) {
        return (Menu) find(id);
    }

    private MenuItem find(String id) {
        for (Menu menu : bar.getMenus()) {
            MenuItem found = find(menu, id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static MenuItem find(MenuItem item, String id) {
        if (id.equals(item.getId())) {
            return item;
        }
        if (item instanceof Menu menu) {
            for (MenuItem child : menu.getItems()) {
                MenuItem found = find(child, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private List<String> fileIds() {
        List<String> ids = new ArrayList<>();
        menu("menuFile").getItems().stream().filter(i -> i.getId() != null).forEach(i -> ids.add(i.getId()));
        return ids;
    }

    private void press(FxRobot robot, KeyCode... keys) {
        robot.press(keys);
        for (int i = keys.length - 1; i >= 0; i--) {
            robot.release(keys[i]);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    // ---- structure ----

    @Test
    void theBarHasFileSettingsAndHelpMenus(FxRobot robot) {
        build(robot, Destination.LIST, true);

        assertThat(bar.getId()).isEqualTo("menuBar");
        assertThat(bar.getMenus()).extracting(Menu::getId).containsExactly("menuFile", "menuSettings", "menuHelp");
    }

    @Test
    void theListFileMenuHasNewImportBackupTrashAndExit(FxRobot robot) {
        build(robot, Destination.LIST, true);

        assertThat(fileIds()).containsExactly("menuFileNew", "menuFileImport", "menuFileBackup", "menuFileTrash",
                "menuFileExit");
        assertThat(((Menu) find("menuFileBackup")).getItems()).extracting(MenuItem::getId)
                .containsExactly("menuFileBackupExport", "menuFileBackupRestore");
    }

    @Test
    void theTrashFileMenuOffersMyPanelsInsteadOfTrash(FxRobot robot) {
        build(robot, Destination.TRASH, true);

        assertThat(fileIds()).containsExactly("menuFileNew", "menuFileImport", "menuFileBackup", "menuFilePanels",
                "menuFileExit");
        assertThat(find("menuFileTrash")).isNull();
    }

    @Test
    void theEditorFileMenuHasSaveAndSaveAsAndTheSavedVersionsExportText(FxRobot robot) {
        build(robot, Destination.LIST, true);
        String listExport = find("menuFileBackupExport").getText();

        show(robot, Destination.EDITOR, true);

        assertThat(fileIds()).containsExactly("menuFileNew", "menuFileSave", "menuFileSaveAs", "menuFileImport",
                "menuFileBackup", "menuFileTrash", "menuFileExit");
        assertThat(find("menuFileBackupExport").getText()).isEqualTo(messages.get("menu.file.backup.exportAllSaved"))
                .isNotEqualTo(listExport);
    }

    @Test
    void switchingScreensReplacesTheFileItemsInTheSameMenuAndLeavesTheOtherMenus(FxRobot robot) {
        build(robot, Destination.LIST, true);
        Menu file = menu("menuFile");
        Menu settings = menu("menuSettings");

        show(robot, Destination.EDITOR, true);
        assertThat(fileIds()).contains("menuFileSave");
        show(robot, Destination.TRASH, true);

        assertThat(menu("menuFile")).isSameAs(file);
        assertThat(menu("menuSettings")).isSameAs(settings);
        assertThat(fileIds()).doesNotContain("menuFileSave", "menuFileSaveAs", "menuFileTrash");
        assertThat(file.getItems().stream().filter(i -> "menuFileNew".equals(i.getId()))).hasSize(1);
    }

    @Test
    void settingsAndHelpMenusHaveTheirItems(FxRobot robot) {
        build(robot, Destination.LIST, true);

        assertThat(menu("menuSettings").getItems()).extracting(MenuItem::getId)
                .containsExactly("menuSettingsLanguage", "menuSettingsAppearance", null, "menuSettingsAutoUpdate");
        assertThat(menu("menuSettingsLanguage").getItems()).extracting(MenuItem::getId)
                .containsExactly("language-uk", "language-en");
        assertThat(menu("menuSettingsAppearance").getItems()).extracting(MenuItem::getId)
                .contains("mode-light", "mode-dark", "palette-blue");
        assertThat(menu("menuHelp").getItems()).extracting(MenuItem::getId)
                .containsExactly("menuHelpDocs", "menuHelpRepo", "menuHelpCheckUpdates", null, "menuHelpAbout");
    }

    // ---- enabled state ----

    @Test
    void withoutAStorageEverythingThatNeedsItIsDisabled(FxRobot robot) {
        build(robot, Destination.LIST, false);

        assertThat(find("menuFileNew").isDisable()).isTrue();
        assertThat(find("menuFileImport").isDisable()).isTrue();
        assertThat(find("menuFileBackup").isDisable()).isTrue();
        assertThat(find("menuFileTrash").isDisable()).isTrue();
        assertThat(find("menuFileExit").isDisable()).isFalse();
    }

    @Test
    void withAStorageNewImportAndRestoreAreEnabled(FxRobot robot) {
        build(robot, Destination.LIST, true);

        assertThat(find("menuFileNew").isDisable()).isFalse();
        assertThat(find("menuFileImport").isDisable()).isFalse();
        assertThat(find("menuFileBackupRestore").isDisable()).isFalse();
        assertThat(find("menuFileTrash").isDisable()).isFalse();
    }

    @Test
    void exportAllIsDisabledWithoutActivePanelsAndFollowsTheListing(FxRobot robot) {
        build(robot, Destination.LIST, true);
        assertThat(find("menuFileBackupExport").isDisable()).as("no panels").isTrue();

        onFx(robot, () -> listing.set(withActive()));
        assertThat(find("menuFileBackupExport").isDisable()).as("one active panel").isFalse();

        onFx(robot, () -> listing.set(empty()));
        assertThat(find("menuFileBackupExport").isDisable()).isTrue();
    }

    @Test
    void whileTheStorageIsBusyNewImportAndRestoreAreDisabledAndExportToo(FxRobot robot) {
        build(robot, Destination.LIST, true);
        onFx(robot, () -> listing.set(withActive()));

        onFx(robot, () -> busy.set(true));

        assertThat(find("menuFileNew").isDisable()).isTrue();
        assertThat(find("menuFileImport").isDisable()).isTrue();
        assertThat(find("menuFileBackupRestore").isDisable()).isTrue();
        assertThat(find("menuFileBackupExport").isDisable()).isTrue();
        assertThat(find("menuFileTrash").isDisable()).as("navigation stays available").isFalse();

        onFx(robot, () -> busy.set(false));
        assertThat(find("menuFileNew").isDisable()).isFalse();
        assertThat(find("menuFileBackupExport").isDisable()).isFalse();
    }

    @Test
    void withoutAnEditorSaveAndSaveAsAreDisabled(FxRobot robot) {
        build(robot, Destination.EDITOR, true);

        assertThat(find("menuFileSave").isDisable()).isTrue();
        assertThat(find("menuFileSaveAs").isDisable()).isTrue();
    }

    // ---- accelerators and actions ----

    @Test
    void theAcceleratorsAreTheDocumentedOnes(FxRobot robot) {
        build(robot, Destination.EDITOR, true);

        assertThat(find("menuFileNew").getAccelerator())
                .isEqualTo(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN));
        assertThat(find("menuFileSave").getAccelerator())
                .isEqualTo(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN));
        assertThat(find("menuFileSaveAs").getAccelerator()).isEqualTo(
                new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
        assertThat(find("menuFileImport").getAccelerator())
                .isEqualTo(new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN));
        assertThat(find("menuHelpDocs").getAccelerator()).isEqualTo(new KeyCodeCombination(KeyCode.F1));
        if (MAC) {
            assertThat(find("menuFileExit").getAccelerator()).as("Cmd+Q belongs to macOS").isNull();
        } else {
            assertThat(find("menuFileExit").getAccelerator())
                    .isEqualTo(new KeyCodeCombination(KeyCode.Q, KeyCombination.SHORTCUT_DOWN));
        }
    }

    @Test
    void controlNRunsTheNewPanelActionAndControlOTheImportAction(FxRobot robot) {
        build(robot, Destination.LIST, true);
        onFx(robot, () -> bar.getScene().getRoot().requestFocus());
        KeyCode shortcut = MAC ? KeyCode.META : KeyCode.CONTROL;

        press(robot, shortcut, KeyCode.N);
        press(robot, shortcut, KeyCode.O);

        assertThat(calls.created).hasValue(1);
        assertThat(calls.imported).hasValue(1);
    }

    @Test
    void theAcceleratorsDoNothingWhileTheStorageIsBusy(FxRobot robot) {
        build(robot, Destination.LIST, true);
        onFx(robot, () -> {
            busy.set(true);
            bar.getScene().getRoot().requestFocus();
        });
        KeyCode shortcut = MAC ? KeyCode.META : KeyCode.CONTROL;

        press(robot, shortcut, KeyCode.N);
        press(robot, shortcut, KeyCode.O);

        assertThat(calls.created).hasValue(0);
        assertThat(calls.imported).hasValue(0);
    }

    @Test
    void theActionsOfTheOtherFileItemsRunWhenTheyAreFired(FxRobot robot) {
        build(robot, Destination.LIST, true);
        onFx(robot, () -> listing.set(withActive()));

        onFx(robot, () -> {
            find("menuFileBackupExport").fire();
            find("menuFileBackupRestore").fire();
            find("menuFileTrash").fire();
            find("menuFileExit").fire();
        });

        assertThat(calls.exported).hasValue(1);
        assertThat(calls.restored).hasValue(1);
        assertThat(calls.navigated).hasValue(1);
        assertThat(calls.exited).hasValue(1);
    }

    // ---- settings ----

    @Test
    void theAutoUpdateItemIsBoundToTheSettingInBothDirections(FxRobot robot) {
        build(robot, Destination.LIST, true);
        CheckMenuItem item = (CheckMenuItem) find("menuSettingsAutoUpdate");
        assertThat(item.isSelected()).isTrue();

        onFx(robot, () -> autoUpdate.set(false));
        assertThat(item.isSelected()).as("the setting drives the item").isFalse();

        onFx(robot, () -> item.setSelected(true));
        assertThat(autoUpdate.get()).as("the item drives the setting").isTrue();
    }

    @Test
    void theLanguageRadiosShowTheCurrentLanguageAndSwitchIt(FxRobot robot) {
        build(robot, Destination.LIST, true);
        javafx.scene.control.RadioMenuItem uk = (javafx.scene.control.RadioMenuItem) find("language-uk");
        javafx.scene.control.RadioMenuItem en = (javafx.scene.control.RadioMenuItem) find("language-en");
        assertThat(uk.isSelected()).isTrue();
        assertThat(en.isSelected()).isFalse();
        Locale before = messages.locale();

        try {
            onFx(robot, en::fire);

            assertThat(messages.locale()).isEqualTo(Messages.EN);
        } finally {
            messages.setLocale(before);
        }
    }

    @Test
    void theAppearanceRadiosChangeTheThemeChoice(FxRobot robot) {
        build(robot, Destination.LIST, true);
        ThemeChoice before = theme.get();

        onFx(robot, () -> find("mode-dark").fire());

        assertThat(theme.get().mode()).isNotEqualTo(before.mode());
        assertThat(theme.get().palette()).isEqualTo(before.palette());
    }

    @Test
    void theUpdateCheckItemIsEnabledWhenNothingIsRunning(FxRobot robot) {
        build(robot, Destination.LIST, true);

        assertThat(find("menuHelpCheckUpdates").isDisable()).isFalse();
    }
}
