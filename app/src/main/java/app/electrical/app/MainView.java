package app.electrical.app;

import app.electrical.app.editor.EditorScreen;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelListScreen;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.Screen;
import app.electrical.app.panels.StoreErrors;
import app.electrical.app.panels.TrashScreen;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.AppearanceMenu;
import app.electrical.app.settings.WindowSize;
import app.electrical.app.update.UpdateFlow;
import app.electrical.app.update.UpdateMenu;
import app.electrical.core.storage.PanelStore;
import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignH;
import org.kordamp.ikonli.materialdesign2.MaterialDesignV;

/**
 * The main window content: navigation (panel list, trash, language) and the current screen. A language change
 * rebuilds the whole view in the new language.
 */
final class MainView extends BorderPane {

    private enum Destination { LIST, TRASH, EDITOR }

    private final Messages messages;
    private final Background background;
    private final Appearance appearance;
    private final IntegerProperty addElementPhases;
    private final BooleanProperty translucent;
    private final ObjectProperty<WindowSize> addElementSize;
    private final Documentation documentation;
    private final UpdateFlow updates;
    private final BooleanProperty autoUpdateCheck;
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
        this.documentation = documentation;
        this.updates = updates;
        this.autoUpdateCheck = autoUpdateCheck;
        updates.bind(() -> getScene() == null ? null : getScene().getWindow(), this::confirmExit);
        getStyleClass().add("main-view");
        messages.localeProperty().addListener((o, was, now) -> rebuild());
        // F1 opens the documentation from every screen
        KeyCodeCombination help = new KeyCodeCombination(KeyCode.F1);
        sceneProperty().addListener((o, was, now) -> {
            if (was != null) {
                was.getAccelerators().remove(help);
            }
            if (now != null) {
                now.getAccelerators().put(help, this::openHelp);
            }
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

    private void openHelp() {
        documentation.open(messages, getScene() == null ? null : getScene().getWindow());
    }

    /** The storage is open: show the panel list. */
    void storeReady(PanelStore store) {
        model = new PanelsModel(store, background);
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
        setTop(navigation());
        setBottom(versionLine());
        if (storageFailure != null) {
            Label error = new Label(StoreErrors.describe(messages, storageFailure));
            error.getStyleClass().add("error-text");
            error.setId("errorMessage");
            error.setPadding(new Insets(16));
            screen = null;
            setCenter(error);
            return;
        }
        if (model == null) {
            screen = null;
            setCenter(new Label(messages.get("common.loading")));
            return;
        }
        screen = switch (destination) {
            case LIST -> new PanelListScreen(messages, model, this::openEditor);
            case TRASH -> new TrashScreen(messages, model);
            case EDITOR -> new EditorScreen(messages, model, background, editedPanelId,
                    () -> go(Destination.LIST), appearance.schematicPalette(), addElementPhases, translucent, addElementSize);
        };
        setCenter(screen.node());
    }

    private void go(Destination target) {
        // an editor with unsaved changes asks before it is left
        if (screen != null && !screen.confirmLeave()) {
            return;
        }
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

    /** The version label, or null when the version is unknown (no resource): then there is no line at all. */
    private Label versionLine() {
        AppVersion version = AppVersion.load();
        if (version.version().isEmpty()) {
            return null;
        }
        Label line = new Label(version.commit().isEmpty()
                ? messages.get("footer.version", "version", version.version())
                : messages.get("footer.versionCommit", "version", version.version(), "commit", version.commit()));
        line.getStyleClass().addAll("muted", "text-small");
        line.setId("versionLine");
        line.setPadding(new Insets(2, 16, 4, 16));
        BorderPane.setAlignment(line, Pos.CENTER_RIGHT);
        return line;
    }

    private HBox navigation() {
        ToggleGroup group = new ToggleGroup();
        ToggleButton panels = new ToggleButton(messages.get("panels.myPanels"));
        panels.setId("navPanels");
        panels.setGraphic(new FontIcon(MaterialDesignV.VIEW_LIST));
        ToggleButton trash = new ToggleButton(messages.get("panels.home.trash"));
        trash.setId("navTrash");
        trash.setGraphic(new FontIcon(MaterialDesignD.DELETE));
        for (ToggleButton button : new ToggleButton[] {panels, trash}) {
            button.setToggleGroup(group);
            // a selected toggle stays selected: re-clicking it must not leave the group without selection
            button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (button.isSelected()) {
                    e.consume();
                }
            });
        }
        (destination == Destination.TRASH ? trash : panels).setSelected(destination != Destination.EDITOR);
        panels.setOnAction(e -> go(Destination.LIST));
        trash.setOnAction(e -> go(Destination.TRASH));
        panels.setDisable(model == null);
        trash.setDisable(model == null);

        ComboBox<Locale> language = new ComboBox<>();
        language.setId("languageBox");
        language.getItems().setAll(Messages.SUPPORTED);
        language.setValue(messages.locale());
        language.setConverter(new StringConverter<>() {
            @Override
            public String toString(Locale locale) {
                return locale == null ? "" : messages.get("common.languages." + locale.getLanguage());
            }

            @Override
            public Locale fromString(String text) {
                return Messages.UK;
            }
        });
        language.setOnAction(e -> {
            if (language.getValue() != null && !language.getValue().equals(messages.locale())) {
                messages.setLocale(language.getValue());
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label title = new Label(messages.get("app.title"));
        title.getStyleClass().add("title-4");
        Button help = new Button(messages.get("common.help"), new FontIcon(MaterialDesignH.HELP_CIRCLE_OUTLINE));
        help.setId("helpButton");
        help.setTooltip(new Tooltip(messages.get("common.helpTitle")));
        help.setOnAction(e -> openHelp());
        HBox bar = new HBox(12, title, panels, trash, spacer, help, new UpdateMenu(messages, updates, autoUpdateCheck), new AppearanceMenu(messages, appearance), new Label(messages.get("common.language")), language);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 16, 8, 16));
        bar.getStyleClass().add("nav-bar");
        bar.setId("navigation");
        return bar;
    }
}
