package app.electrical.app;

import app.electrical.app.editor.EditorScreen;
import app.electrical.app.i18n.Messages;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.AppearanceItems;
import app.electrical.app.update.UpdateFlow;
import app.electrical.core.storage.PanelListing;
import java.util.Locale;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.stage.Window;

/**
 * The menu bar of the main window (File, Settings, Help). The bar is built once (again only after a language change);
 * for every screen only the items of the File menu are replaced, because the File menu differs between the panel
 * list / trash and the editor (and a system menu bar, as on macOS, is better not replaced as a whole).
 */
final class AppMenus {

    /** What the File menu needs from the screen that is shown; the actions run on the FX thread. */
    record FileContext(Destination destination, boolean storageReady, ObservableValue<PanelListing> listing,
                       ObservableValue<Boolean> busy,
                       EditorScreen editor, Runnable newPanel, Runnable importPanel, Runnable exportAll, Runnable restore,
                       Runnable navigate, Runnable exit) {
    }

    private static final KeyCombination NEW = new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination IMPORT = new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination SAVE = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination SAVE_AS = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN,
            KeyCombination.SHIFT_DOWN);
    private static final KeyCombination EXIT = new KeyCodeCombination(KeyCode.Q, KeyCombination.SHORTCUT_DOWN);
    private static final KeyCombination HELP = new KeyCodeCombination(KeyCode.F1);

    private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");

    private final Messages messages;
    private Menu fileMenu;
    private final Appearance appearance;
    private final UpdateFlow updates;
    private final BooleanProperty autoUpdateCheck;
    private final Documentation documentation;
    private final Supplier<Window> window;

    AppMenus(Messages messages, Appearance appearance, UpdateFlow updates, BooleanProperty autoUpdateCheck,
             Documentation documentation, Supplier<Window> window) {
        this.messages = messages;
        this.appearance = appearance;
        this.updates = updates;
        this.autoUpdateCheck = autoUpdateCheck;
        this.documentation = documentation;
        this.window = window;
    }

    /** The menu bar with an empty File menu; {@link #showFile} fills it for the screen that is shown. */
    MenuBar build() {
        fileMenu = new Menu(messages.get("menu.file"));
        fileMenu.setId("menuFile");
        MenuBar bar = new MenuBar(fileMenu, settingsMenu(), helpMenu());
        bar.setId("menuBar");
        bar.setUseSystemMenuBar(true);
        return bar;
    }

    /** Replaces the items of the File menu for the screen that is shown. */
    void showFile(FileContext file) {
        Menu menu = fileMenu;
        menu.getItems().clear();
        // typed text of the editor is committed before the menu is used (a click does not move the focus)
        menu.setOnShowing(e -> {
            if (file.editor() != null) {
                file.editor().commitPendingEdit();
            }
        });
        boolean editor = file.destination() == Destination.EDITOR;
        BooleanBinding busy = file.busy() == null ? Bindings.createBooleanBinding(() -> false)
                : Bindings.createBooleanBinding(() -> file.busy().getValue(), file.busy());
        MenuItem create = item("menuFileNew", "menu.file.new", NEW, file.newPanel());
        create.setDisable(!file.storageReady());
        if (file.storageReady()) {
            create.disableProperty().bind(busy);
        }
        menu.getItems().addAll(create, new SeparatorMenuItem());
        if (editor) {
            MenuItem save = item("menuFileSave", "menu.file.save", SAVE, file.editor() == null ? null : file.editor()::save);
            MenuItem saveAs = item("menuFileSaveAs", "menu.file.saveAs", SAVE_AS,
                    file.editor() == null ? null : file.editor()::saveAs);
            if (file.editor() == null) {
                save.setDisable(true);
                saveAs.setDisable(true);
            } else {
                save.disableProperty().bind(file.editor().canSaveProperty().not());
                saveAs.disableProperty().bind(file.editor().canSaveAsProperty().not());
            }
            menu.getItems().addAll(save, saveAs, new SeparatorMenuItem());
        }
        MenuItem importPanel = item("menuFileImport", "menu.file.import", IMPORT, file.importPanel());
        Menu backup = new Menu(messages.get("menu.file.backup"));
        backup.setId("menuFileBackup");
        MenuItem exportAll = item("menuFileBackupExport",
                editor ? "menu.file.backup.exportAllSaved" : "menu.file.backup.exportAll", null, file.exportAll());
        MenuItem restore = item("menuFileBackupRestore", "menu.file.backup.restore", null, file.restore());
        backup.getItems().addAll(exportAll, restore);
        boolean trash = file.destination() == Destination.TRASH;
        MenuItem navigate = item(trash ? "menuFilePanels" : "menuFileTrash",
                trash ? "menu.file.panels" : "menu.file.trash", null, file.navigate());
        // Cmd+Q belongs to the application menu of macOS; whether JavaFX routes it here is unverified, so no accelerator
        MenuItem exit = item("menuFileExit", "menu.file.exit", MAC ? null : EXIT, file.exit());
        if (!file.storageReady()) {
            importPanel.setDisable(true);
            backup.setDisable(true);
            navigate.setDisable(true);
        } else {
            importPanel.disableProperty().bind(busy);
            restore.disableProperty().bind(busy);
            exportAll.disableProperty().bind(busy.or(Bindings.createBooleanBinding(
                    () -> file.listing().getValue().active().isEmpty(), file.listing())));
        }
        menu.getItems().addAll(importPanel, backup, new SeparatorMenuItem(), navigate, new SeparatorMenuItem(), exit);
    }

    private Menu settingsMenu() {
        Menu menu = new Menu(messages.get("menu.settings"));
        menu.setId("menuSettings");
        Menu language = new Menu(messages.get("menu.settings.language"));
        language.setId("menuSettingsLanguage");
        ToggleGroup group = new ToggleGroup();
        for (Locale locale : Messages.SUPPORTED) {
            RadioMenuItem choice = new RadioMenuItem(messages.get("common.languages." + locale.getLanguage()));
            choice.setMnemonicParsing(false);
            choice.setId("language-" + locale.getLanguage());
            choice.setToggleGroup(group);
            choice.setSelected(locale.equals(messages.locale()));
            choice.setOnAction(e -> {
                if (!locale.equals(messages.locale())) {
                    messages.setLocale(locale);
                }
            });
            language.getItems().add(choice);
        }
        Menu look = new Menu(messages.get("menu.settings.appearance"));
        look.setId("menuSettingsAppearance");
        AppearanceItems.addTo(look, messages, appearance);
        CheckMenuItem automatic = new CheckMenuItem(messages.get("update.auto"));
        automatic.setId("menuSettingsAutoUpdate");
        automatic.selectedProperty().bindBidirectional(autoUpdateCheck);
        menu.getItems().addAll(language, look, new SeparatorMenuItem(), automatic);
        return menu;
    }

    private Menu helpMenu() {
        Menu menu = new Menu(messages.get("menu.help"));
        menu.setId("menuHelp");
        MenuItem docs = item("menuHelpDocs", "menu.help.docs", HELP, () -> documentation.open(messages, window.get()));
        MenuItem repo = item("menuHelpRepo", "menu.help.repo", null, () -> documentation.openLink(AboutDialog.REPOSITORY));
        MenuItem check = item("menuHelpCheckUpdates", "menu.help.checkUpdates", null, updates::checkManually);
        // no second check while one is running or an update is being installed
        check.disableProperty().bind(updates.busyProperty());
        MenuItem about = item("menuHelpAbout", "menu.help.about", null,
                () -> new AboutDialog(messages, window.get(), documentation).show());
        menu.getItems().addAll(docs, repo, check, new SeparatorMenuItem(), about);
        return menu;
    }

    private MenuItem item(String id, String key, KeyCombination accelerator, Runnable action) {
        MenuItem item = new MenuItem(messages.get(key));
        item.setId(id);
        if (accelerator != null) {
            item.setAccelerator(accelerator);
        }
        if (action != null) {
            item.setOnAction(e -> action.run());
        }
        return item;
    }
}
