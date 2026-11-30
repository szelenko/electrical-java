package app.electrical.app;

import app.electrical.app.editor.EditorScreen;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.NameDialog;
import app.electrical.app.panels.PanelFiles;
import app.electrical.app.panels.PanelListScreen;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.Screen;
import app.electrical.app.panels.StoreErrors;
import app.electrical.app.panels.TrashScreen;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.WindowSize;
import app.electrical.app.update.UpdateFlow;
import app.electrical.core.storage.PanelStore;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * The main window content: the menu bar and the current screen. A language change
 * rebuilds the whole view in the new language.
 */
final class MainView extends BorderPane {

    private final Messages messages;
    private final Background background;
    private final Appearance appearance;
    private final IntegerProperty addElementPhases;
    private final BooleanProperty translucent;
    private final ObjectProperty<WindowSize> addElementSize;
    private final AppMenus menus;
    private MenuBar menuBar;
    private PanelsModel model;
    private Destination destination = Destination.LIST;
    private String editedPanelId = "";
    private Screen screen;
    private Throwable storageFailure;

    MainView(Messages messages, Background background, Appearance appearance, IntegerProperty addElementPhases,
             BooleanProperty translucent, ObjectProperty<WindowSize> addElementSize, Documentation documentation,
             UpdateFlow updates, BooleanProperty autoUpdateCheck) {
        this.messages = messages;
        this.background = background;
        this.appearance = appearance;
        this.addElementPhases = addElementPhases;
        this.translucent = translucent;
        this.addElementSize = addElementSize;
        this.menus = new AppMenus(messages, appearance, updates, autoUpdateCheck, documentation, this::window);
        updates.bind(this::window, this::confirmExit);
        getStyleClass().add("main-view");
        messages.localeProperty().addListener((o, was, now) -> {
            // new texts: the menu bar is built again, otherwise only its File menu follows the screen
            menuBar = null;
            rebuild();
        });
        rebuild();
    }

    /**
     * Before the application exits for an update: the open editor asks about unsaved changes, and so does a kept editor
     * session (left earlier with unsaved changes, still in memory); false keeps the application.
     */
    private boolean confirmExit() {
        if (screen != null && !screen.confirmLeave()) {
            return false;
        }
        if (model == null || !model.hasKept()) {
            return true;
        }
        ButtonType leave = new ButtonType(messages.get("editor.leave"), ButtonBar.ButtonData.OK_DONE);
        ButtonType stay = new ButtonType(messages.get("editor.stay"), ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, messages.get("update.keptConfirm"), leave, stay);
        alert.setHeaderText(null);
        if (getScene() != null) {
            alert.initOwner(getScene().getWindow());
        }
        return alert.showAndWait().orElse(stay) == leave;
    }

    /** The storage is open: show the panel list. */
    void storeReady(PanelStore store) {
        model = new PanelsModel(store, background);
        // the list and the trash show a failed file action themselves; the editor has no place for it
        model.errorProperty().addListener((o, was, failure) -> {
            if (failure != null && destination == Destination.EDITOR) {
                Alert alert = new Alert(Alert.AlertType.ERROR, StoreErrors.describe(messages, failure));
                alert.setHeaderText(null);
                alert.initOwner(window());
                model.clearError();
                alert.showAndWait();
            }
        });
        model.reload();
        rebuild();
    }

    /** The storage could not be opened (the data directory is unusable). */
    void storeFailed(Throwable failure) {
        storageFailure = failure;
        rebuild();
    }

    private void rebuild() {
        if (screen != null) {
            screen.dispose();
        }
        EditorScreen editor = null;
        if (storageFailure != null) {
            Label error = new Label(StoreErrors.describe(messages, storageFailure));
            error.getStyleClass().add("error-text");
            error.setId("errorMessage");
            error.setPadding(new Insets(16));
            screen = null;
            setCenter(error);
        } else if (model == null) {
            screen = null;
            setCenter(new Label(messages.get("common.loading")));
        } else {
            screen = switch (destination) {
                case LIST -> new PanelListScreen(messages, model, this::openEditor);
                case TRASH -> new TrashScreen(messages, model);
                case EDITOR -> {
                    editor = new EditorScreen(messages, model, background, editedPanelId,
                            () -> go(Destination.LIST), this::openEditor, appearance.schematicPalette(),
                            addElementPhases, translucent, addElementSize);
                    yield editor;
                }
            };
            setCenter(screen.node());
        }
        if (menuBar == null) {
            menuBar = menus.build();
            setTop(menuBar);
        }
        showFileMenu(editor);
    }

    private void showFileMenu(EditorScreen editor) {
        boolean ready = model != null;
        PanelFiles files = ready ? new PanelFiles(messages, model, this::window) : null;
        menus.showFile(new AppMenus.FileContext(destination, ready, ready ? model.listingProperty() : null,
                ready ? model.busyProperty() : null, editor, this::newPanel, () -> importPanel(files),
                () -> files.exportAll(), () -> files.restore(),
                () -> go(destination == Destination.TRASH ? Destination.LIST : Destination.TRASH), this::exit));
    }

    private Window window() {
        return getScene() == null ? null : getScene().getWindow();
    }

    /** File > New panel: asks for a name, creates the panel and opens it in the editor. */
    private void newPanel() {
        if (model == null || screen != null && !screen.confirmLeave()) {
            return;
        }
        new NameDialog(messages, window(), messages.get("panels.home.create"), messages.get("panels.home.nameLabel"),
                messages.get("panels.home.createSubmit"), "",
                (name, ok, fail) -> model.create(name, saved -> {
                    ok.accept(saved);
                    editedPanelId = saved.id();
                    show(Destination.EDITOR);
                }, fail)).showAndWait();
    }

    /** File > Import: the panel is imported from one file and opened in the editor. */
    private void importPanel(PanelFiles files) {
        // an editor with unsaved changes asks before the chooser: the imported panel opens in its place
        if (screen != null && !screen.confirmLeave()) {
            return;
        }
        files.importPanel(id -> {
            editedPanelId = id;
            show(Destination.EDITOR);
        });
    }

    private void exit() {
        if (confirmExit()) {
            Platform.exit();
        }
    }

    private void go(Destination target) {
        // an editor with unsaved changes asks before it is left
        if (screen != null && !screen.confirmLeave()) {
            return;
        }
        show(target);
    }

    /** Shows the screen without asking about unsaved changes (the caller has asked already). */
    private void show(Destination target) {
        destination = target;
        if (target != Destination.EDITOR && getScene() != null && getScene().getWindow() instanceof Stage stage) {
            // the full-screen view belongs to the editor (it survives a language switch, not leaving it)
            stage.setFullScreen(false);
        }
        if (model != null) {
            model.clearError();
            // like the online views on mount: read the storage again and start at the first page
            switch (target) {
                case LIST -> {
                    model.pageProperty().set(1);
                    model.reload();
                }
                case TRASH -> {
                    model.trashPageProperty().set(1);
                    model.reload();
                }
                case EDITOR -> { }
            }
        }
        rebuild();
    }

    private void openEditor(String panelId) {
        editedPanelId = panelId;
        go(Destination.EDITOR);
    }
}
