package app.electrical.app.editor;

import app.electrical.app.Background;
import app.electrical.app.export.ExportDialog;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.Confirm;
import app.electrical.app.panels.NameDialog;
import app.electrical.app.panels.NameForm;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.Screen;
import app.electrical.app.panels.StoreErrors;
import app.electrical.app.settings.WindowSize;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.ViolationItems;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.Limits;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.WireColour;
import app.electrical.core.summary.Describer;
import app.electrical.core.summary.Translate;
import app.electrical.core.validation.Violation;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.StringConverter;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignD;
import org.kordamp.ikonli.materialdesign2.MaterialDesignE;
import org.kordamp.ikonli.materialdesign2.MaterialDesignF;
import org.kordamp.ikonli.materialdesign2.MaterialDesignL;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;
import org.kordamp.ikonli.materialdesign2.MaterialDesignR;
import org.kordamp.ikonli.materialdesign2.MaterialDesignU;
import org.kordamp.ikonli.materialdesign2.MaterialDesignV;

/**
 * The panel editor screen: header with rename / trash / save / export, the toolbar, the interactive schematic, the
 * properties panel, short circuits, violations and the content table. Editing state lives in {@link EditorModel};
 * unsaved work survives leaving the screen (like the web editor, the last one is kept in {@link PanelsModel}) so a
 * language switch or a return keeps it.
 */
public final class EditorScreen implements Screen {

    private static final double SHORT_CIRCUIT_AREA_HEIGHT = 190;

    private record Loaded(StoredPanel stored, EditorSession session, EditorModel.Analysis analysis,
                          EditorModel.Snapshot snapshot) {
    }

    private final Messages messages;
    private final PanelsModel panels;
    private final Background background;
    private final Runnable back;
    private final Consumer<String> openCopy;
    private final BooleanProperty canSave = new SimpleBooleanProperty(false);
    private final BooleanProperty canSaveAs = new SimpleBooleanProperty(false);
    private final ObjectBinding<SchematicPalette> palette;
    private final IntegerProperty phases;
    private final BooleanProperty translucent;
    private final ObjectProperty<WindowSize> addElementSize;
    private final BorderPane root = new BorderPane();
    private final Button backButton;
    private final EventHandler<KeyEvent> shortcuts = this::onKey;
    private final EventHandler<WindowEvent> closeGuard = this::onCloseRequest;
    private final InvalidationListener fullscreenListener = o -> syncFullscreen();
    private final Map<Button, ReasonHint> hints = new HashMap<>();
    private EditorModel model;
    private SchematicView view;
    private Scene attachedScene;
    private Window attachedWindow;
    private Stage attachedStage;
    private boolean disposed;
    /** The session is dropped (the panel went to the trash, or a "Save as" copy took over): leaving asks nothing. */
    private boolean sessionDropped;

    // controls updated from the model
    private Button trashButton;
    private Label dirtyLabel;
    private Button undoButton;
    private Button redoButton;
    private Button deleteButton;
    private Label limitLabel;
    private ToggleButton translucentButton;
    private ToggleButton fullscreenButton;
    private Button addRail;
    private Button addInput;
    private Button addOutput;
    private Button addElement;
    private ComboBox<WireColour> colourBox;
    private final VBox lower = new VBox(8);
    private Label noticeLabel;
    private boolean showTable;

    /**
     * @param palette     the schematic colours of the active theme (null: light)
     * @param phases      the persisted phase mode of the add-element dialog, 1 or 3 (null: not persisted)
     * @param translucent the persisted translucent mode of the editor (null: not persisted)
     */
    public EditorScreen(Messages messages, PanelsModel panels, Background background, String panelId, Runnable back,
                        Consumer<String> openCopy, ObjectBinding<SchematicPalette> palette, IntegerProperty phases,
                        BooleanProperty translucent, ObjectProperty<WindowSize> addElementSize) {
        this.messages = messages;
        this.panels = panels;
        this.background = background;
        this.back = back;
        this.openCopy = openCopy;
        this.palette = palette;
        this.phases = phases;
        this.translucent = translucent;
        this.addElementSize = addElementSize;
        root.setId("editorScreen");
        root.setPadding(new Insets(8, 12, 8, 12));
        backButton = new Button(messages.get("editor.backToList"), new FontIcon(MaterialDesignA.ARROW_LEFT));
        backButton.setId("backButton");
        backButton.setOnAction(e -> back.run());
        root.setTop(new HBox(8, backButton));
        root.setCenter(new Label(messages.get("common.loading")));
        root.sceneProperty().addListener((o, was, now) -> attach(now));
        // everything the load needs from the FX-only state is taken here
        Translate texts = messages.texts();
        EditorSession kept = panels.takeKept(panelId);
        SchematicPalette colours = palette != null ? palette.get() : SchematicPalette.LIGHT;
        panels.load(panelId, stored -> compute(texts, stored, kept, colours), this::render, failure -> {
            Label error = new Label(StoreErrors.describe(messages, failure));
            error.getStyleClass().add("error-text");
            error.setId("errorMessage");
            root.setCenter(error);
        });
    }

    /** Runs off the FX thread: the session, its analysis and the drawing of the stored content. */
    private static Loaded compute(Translate texts, StoredPanel stored, EditorSession kept, SchematicPalette colours) {
        EditorSession session = kept != null && kept.readOnly() == stored.isTrashed() ? kept
                : new EditorSession(stored.panel().content(), stored.isTrashed());
        PanelContent content = session.content();
        EditorModel.Analysis analysis = EditorModel.Analysis.of(content);
        return new Loaded(stored, session, analysis,
                EditorModel.snapshotOf(texts, content, analysis.shortCircuitWires(), colours));
    }

    // ---- building ----

    private void render(Loaded loaded) {
        if (disposed) {
            if (loaded.session().dirty() && !loaded.session().readOnly()) {
                panels.keep(loaded.stored().id(), loaded.session());
            }
            return;
        }
        model = new EditorModel(messages, background, loaded.stored(), loaded.session(), loaded.analysis(),
                loaded.snapshot());
        if (phases != null) {
            model.phaseModeProperty().set(phases.get());
            model.phaseModeProperty().bindBidirectional(phases);
        }
        if (translucent != null) {
            model.translucentProperty().set(translucent.get());
            model.translucentProperty().bindBidirectional(translucent);
        }
        if (palette != null) {
            model.paletteProperty().bind(palette);
        }
        view = new SchematicView(model);
        view.setId("schematicView");
        view.paletteProperty().bind(model.paletteProperty());
        PropertiesPanel properties = new PropertiesPanel(model);

        StackPane canvas = new StackPane(view, zoomButtons(), hintLabel(), noticeLabel());
        canvas.setMinSize(0, 0);
        BorderPane center = new BorderPane(canvas);
        ScrollPane lowerScroll = new ScrollPane(lower);
        lowerScroll.setFitToWidth(true);
        lowerScroll.setPrefHeight(SHORT_CIRCUIT_AREA_HEIGHT);
        lowerScroll.setMaxHeight(SHORT_CIRCUIT_AREA_HEIGHT);
        center.setBottom(lowerScroll);
        BorderPane.setMargin(lowerScroll, new Insets(8, 0, 0, 0));
        root.setTop(new VBox(6, header(), toolbar()));
        root.setCenter(center);
        root.setRight(properties);
        BorderPane.setMargin(properties, new Insets(0, 0, 0, 8));

        for (Observable property : new Observable[] {model.dirtyProperty(), model.canUndoProperty(),
                model.canRedoProperty(), model.undoLabelProperty(), model.redoLabelProperty(),
                model.selectionProperty(), model.snapshotProperty(), model.drawingProperty(),
                model.phaseModeProperty(), model.savingProperty(), model.translucentProperty()}) {
            property.addListener(o -> updateControls());
        }
        // the lists below depend on the analysis only (the snapshot changes with every edit and halo)
        model.analysisProperty().addListener(o -> rebuildLower());
        updateControls();
        rebuildLower();
        PanelsModel.Notice notice = panels.takeNotice(loaded.stored().id());
        if (notice != null) {
            model.say(notice.text(), notice.error());
        }
        attach(root.getScene());
    }

    private Node header() {
        Label name = new Label(model.stored().name());
        name.getStyleClass().add("title-2");
        name.setId("editorPanelName");
        Button rename = new Button(messages.get("common.rename"), new FontIcon(MaterialDesignP.PENCIL));
        rename.setId("renameButton");
        trashButton = new Button(messages.get("common.delete"), new FontIcon(MaterialDesignD.DELETE));
        trashButton.setId("trashButton");
        trashButton.setOnAction(e -> moveToTrash());
        HBox nameSlot = new HBox(10);
        nameSlot.setAlignment(Pos.CENTER_LEFT);
        Runnable showName = () -> {
            name.setText(model.stored().name());
            nameSlot.getChildren().setAll(name);
            if (model.readOnly()) {
                Label inTrash = new Label(messages.get("panels.view.inTrash"));
                inTrash.getStyleClass().add("muted");
                nameSlot.getChildren().add(inTrash);
            }
        };
        rename.setOnAction(e -> {
            NameForm form = new NameForm(messages, model.stored().name(), messages.get("common.save"),
                    (value, ok, fail) -> panels.rename(model.panelId(), value, ok, fail), renamed -> {
                        model.noteRenamed(renamed);
                        showName.run();
                    }, showName);
            nameSlot.getChildren().setAll(form);
            form.focusField();
        });
        showName.run();

        dirtyLabel = new Label();
        dirtyLabel.setId("dirtyLabel");
        Button export = new Button(messages.get("editor.export.button"), new FontIcon(MaterialDesignF.FILE_PDF_BOX));
        export.setId("exportPdfButton");
        Label status = new Label();
        status.setId("exportStatus");
        export.setOnAction(e -> openExport(status));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(10, backButton, nameSlot, rename);
        if (!model.readOnly()) {
            row.getChildren().add(trashButton);
        }
        row.getChildren().add(spacer);
        if (!model.readOnly()) {
            row.getChildren().add(dirtyLabel);
        }
        row.getChildren().addAll(export, status);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** Whether "Save" does anything now: unsaved changes, not saving, not read-only. */
    public ReadOnlyBooleanProperty canSaveProperty() {
        return canSave;
    }

    /** Whether "Save as" is available: an editable panel that is not being saved. */
    public ReadOnlyBooleanProperty canSaveAsProperty() {
        return canSaveAs;
    }

    /** Saves the panel (the File menu's Save). */
    public void save() {
        commitPendingEdit();
        if (canSave.get()) {
            model.save(panels, null, null);
        }
    }

    /**
     * Saves the current content, unsaved edits included, as a new panel under a name the user chooses, and opens the
     * copy; the original keeps its last saved state. Refused with the violations like a save.
     */
    public void saveAs() {
        commitPendingEdit();
        if (!canSaveAs.get()) {
            return;
        }
        model.saveAs(content -> new NameDialog(messages, root.getScene().getWindow(),
                messages.get("editor.saveAs.title"), messages.get("panels.home.nameLabel"),
                messages.get("editor.saveAs.submit"), messages.get("panels.duplicateName", "name", model.stored().name()),
                (name, ok, fail) -> panels.createFrom(name, content, result -> {
                    ok.accept(result.panel());
                    sessionDropped = true;
                    int n = result.shortCircuits().size();
                    panels.leaveNotice(result.panel().id(), new PanelsModel.Notice(n > 0
                            ? messages.get("panels.view.savedWithShortCircuits", "n", n)
                            : messages.get("panels.view.saved"), n > 0));
                    openCopy.accept(result.panel().id());
                }, fail)).showAndWait());
    }

    /**
     * Commits the text field that has the focus (a draft is committed on Enter or focus loss only): the menu items
     * and their accelerators do not move the focus, so without this a typed value would be left out of a save.
     */
    public void commitPendingEdit() {
        Scene scene = root.getScene();
        if (scene == null || model == null) {
            return;
        }
        Node focus = scene.getFocusOwner();
        for (Node n = focus; n != null; n = n.getParent()) {
            if (n == root) {
                if (focus instanceof TextInputControl) {
                    root.requestFocus();
                }
                return;
            }
        }
    }

    private void moveToTrash() {
        String question = messages.get("panels.moveToTrashConfirm", "name", model.stored().name());
        if (model.dirtyProperty().get()) {
            question += " " + messages.get("panels.unsavedLost");
        }
        if (!Confirm.ask(messages, root.getScene().getWindow(), question, messages.get("common.delete"))) {
            return;
        }
        trashButton.setDisable(true);
        panels.moveToTrash(model.panelId(), () -> {
            // the editing session of a trashed panel is dropped; leaving asks nothing
            sessionDropped = true;
            back.run();
        }, failure -> {
            trashButton.setDisable(false);
            model.say(StoreErrors.describe(messages, failure), true);
        });
    }

    private void openExport(Label status) {
        StoredPanel saved = model.stored();
        ExportDialog.SaveFirst saveFirst = model.dirtyProperty().get() && !model.readOnly()
                ? (onSaved, onFailed) -> model.save(panels, onSaved::accept, () -> onFailed.accept(""))
                : null;
        new ExportDialog(messages, root.getScene().getWindow(), saved, saveFirst, status::setText).show();
    }

    private Node toolbar() {
        undoButton = new Button(null, new FontIcon(MaterialDesignU.UNDO));
        undoButton.setId("undoButton");
        undoButton.setOnAction(e -> model.undo());
        redoButton = new Button(null, new FontIcon(MaterialDesignR.REDO));
        redoButton.setId("redoButton");
        redoButton.setOnAction(e -> model.redo());
        deleteButton = new Button(null, new FontIcon(MaterialDesignD.DELETE_OUTLINE));
        deleteButton.setId("deleteSelectedButton");
        deleteButton.setOnAction(e -> model.deleteSelected());

        colourBox = new ComboBox<>();
        colourBox.getItems().setAll(WireColour.values());
        colourBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(WireColour c) {
                return c == null ? "" : messages.get("domain.colour." + c.code());
            }

            @Override
            public WireColour fromString(String s) {
                return null;
            }
        });
        colourBox.valueProperty().bindBidirectional(model.wireColourProperty());
        colourBox.setId("wireColourBox");
        ComboBox<CrossSection> sectionBox = new ComboBox<>();
        sectionBox.getItems().setAll(CrossSection.values());
        sectionBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(CrossSection c) {
                return c == null ? "" : c.code();
            }

            @Override
            public CrossSection fromString(String s) {
                return null;
            }
        });
        sectionBox.valueProperty().bindBidirectional(model.wireCrossSectionProperty());
        sectionBox.setId("wireSectionBox");
        limitLabel = new Label();
        limitLabel.getStyleClass().add("error-text");

        addRail = addButton("addRailButton", MaterialDesignV.VIEW_SPLIT_HORIZONTAL, "editor.header.addRail",
                "editor.toolbar.addRailTitle", model::addRail, EditorModel.Add.RAIL);
        addInput = addButton("addInputCableButton", MaterialDesignL.LOGIN, "editor.header.addInputCable",
                "editor.history.addInputCable", model::addInputCable, EditorModel.Add.INPUT_CABLE);
        addOutput = addButton("addOutputCableButton", MaterialDesignL.LOGOUT, "editor.header.addOutputCable",
                "editor.history.addOutputCable", model::addOutputCable, EditorModel.Add.OUTPUT_CABLE);
        addElement = new Button(null, new FontIcon(MaterialDesignP.PLUS));
        addElement.setId("addElementButton");
        addElement.getStyleClass().add("success");
        addElement.setOnAction(e -> new AddElementDialog(model, root.getScene().getWindow(), addElementSize).showAndWait());

        translucentButton = new ToggleButton(null, new FontIcon(MaterialDesignE.EYE_OUTLINE));
        translucentButton.setId("translucentToggle");
        translucentButton.setTooltip(new Tooltip(messages.get("editor.toolbar.translucentTitle")));
        translucentButton.selectedProperty().bindBidirectional(model.translucentProperty());
        translucentButton.selectedProperty().addListener(o -> syncTranslucentButton());
        syncTranslucentButton();
        fullscreenButton = new ToggleButton(null, new FontIcon(MaterialDesignF.FULLSCREEN));
        fullscreenButton.setId("fullscreenToggle");
        fullscreenButton.setOnAction(e -> toggleFullscreen());
        syncFullscreen();

        Node[] edit = {hinted(undoButton), hinted(redoButton), hinted(deleteButton),
                new Separator(Orientation.VERTICAL), new Label(messages.get("editor.toolbar.wireColour")), colourBox,
                new Label(messages.get("editor.toolbar.wireCrossSection")), sectionBox, limitLabel};
        if (model.readOnly()) {
            // like the web editor: a read-only panel has no editing toolbar
            for (Node node : edit) {
                node.setVisible(false);
                node.setManaged(false);
            }
        }
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(6);
        row.getChildren().addAll(edit);
        row.getChildren().addAll(spacer, hinted(addRail), hinted(addInput), hinted(addOutput), hinted(addElement),
                translucentButton, fullscreenButton);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setId("editorToolbar");
        return row;
    }

    private ReasonHint hinted(Button button) {
        ReasonHint hint = new ReasonHint(button);
        hints.put(button, hint);
        return hint;
    }

    private Button addButton(String id, Ikon icon, String labelKey, String titleKey, Runnable action,
                             EditorModel.Add what) {
        Button button = new Button(messages.get(labelKey), new FontIcon(icon));
        button.setId(id);
        button.setUserData(new String[] {titleKey, what.name()});
        button.setOnAction(e -> action.run());
        return button;
    }

    private Node zoomButtons() {
        Button in = new Button("+");
        in.setId("zoomIn");
        in.setTooltip(new Tooltip(messages.get("editor.canvas.zoomIn")));
        in.setOnAction(e -> view.zoomButton(0.8));
        Button out = new Button("−");
        out.setId("zoomOut");
        out.setTooltip(new Tooltip(messages.get("editor.canvas.zoomOut")));
        out.setOnAction(e -> view.zoomButton(1.25));
        Button fit = new Button(messages.get("editor.canvas.fit"));
        fit.setId("zoomFit");
        fit.setTooltip(new Tooltip(messages.get("editor.canvas.fitLabel")));
        fit.setOnAction(e -> view.fit());
        HBox box = new HBox(4, in, out, fit);
        box.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(box, Pos.TOP_RIGHT);
        StackPane.setMargin(box, new Insets(8));
        return box;
    }

    private Node hintLabel() {
        Label hint = new Label();
        hint.getStyleClass().add("canvas-hint");
        hint.setStyle("-fx-background-color: -color-bg-default; -fx-padding: 4 10 4 10; -fx-background-radius: 4;");
        hint.textProperty().bind(view.hintProperty());
        hint.visibleProperty().bind(view.hintProperty().isNotNull());
        hint.setMouseTransparent(true);
        hint.setWrapText(true);
        hint.setMaxWidth(560);
        StackPane.setAlignment(hint, Pos.BOTTOM_LEFT);
        StackPane.setMargin(hint, new Insets(8));
        return hint;
    }

    private Node noticeLabel() {
        noticeLabel = new Label();
        noticeLabel.setId("editorNotice");
        noticeLabel.setStyle("-fx-background-color: -color-bg-default; -fx-padding: 6 12 6 12; "
                + "-fx-background-radius: 4; -fx-border-radius: 4; -fx-border-color: -color-border-default;");
        noticeLabel.setWrapText(true);
        noticeLabel.setMaxWidth(520);
        noticeLabel.setMouseTransparent(true);
        noticeLabel.setVisible(false);
        model.noticeProperty().addListener((o, was, now) -> {
            noticeLabel.setVisible(now != null);
            if (now != null) {
                noticeLabel.setText(now.text());
                noticeLabel.getStyleClass().remove("error-text");
                if (now.error()) {
                    noticeLabel.getStyleClass().add("error-text");
                }
            }
        });
        StackPane.setAlignment(noticeLabel, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(noticeLabel, new Insets(8));
        return noticeLabel;
    }

    // ---- state ----

    private void updateControls() {
        boolean readOnly = model.readOnly();
        boolean drawing = model.drawingProperty().get() != null;
        canSave.set(model.dirtyProperty().get() && !model.savingProperty().get() && !readOnly);
        canSaveAs.set(!model.savingProperty().get() && !readOnly);
        dirtyLabel.setText(messages.get(model.dirtyProperty().get() ? "panels.view.dirty" : "panels.view.clean"));
        dirtyLabel.getStyleClass().remove("warning-text");
        if (model.dirtyProperty().get()) {
            dirtyLabel.getStyleClass().add("warning-text");
        }
        String undo = drawing ? messages.get(model.drawingProperty().get().bends().isEmpty()
                ? "editor.toolbar.undoCancelWire" : "editor.toolbar.undoRemoveBend")
                : model.undoLabelProperty().get() != null
                ? messages.get("editor.toolbar.undoWith", "label", messages.get(model.undoLabelProperty().get()))
                : messages.get("editor.toolbar.nothingToUndo");
        hints.get(undoButton).set(undo);
        undoButton.setDisable(!drawing && !model.canUndoProperty().get());
        hints.get(redoButton).set(model.redoLabelProperty().get() != null
                ? messages.get("editor.toolbar.redoWith", "label", messages.get(model.redoLabelProperty().get()))
                : messages.get("editor.toolbar.nothingToRedo"));
        redoButton.setDisable(drawing || !model.canRedoProperty().get());
        deleteButton.setDisable(model.selectionProperty().get() == null || readOnly);
        hints.get(deleteButton).set(messages.get("editor.toolbar.deleteSelectedTitle"));
        for (Button b : new Button[] {addRail, addInput, addOutput}) {
            String[] data = (String[]) b.getUserData();
            Optional<String> reason = model.reason(EditorModel.Add.valueOf(data[1]));
            b.setDisable(reason.isPresent());
            hints.get(b).set(reason.orElse(messages.get(data[0])));
        }
        Optional<String> elementReason = readOnly ? Optional.of(messages.get("editor.readOnly")) : Optional.empty();
        addElement.setDisable(elementReason.isPresent());
        hints.get(addElement).set(elementReason.orElse(messages.get("editor.header.addElement")));
        Optional<String> wireLimit = !readOnly && model.content().wires().size() >= Limits.MAX_WIRES
                ? Optional.of(messages.get("editor.reason.wireLimit", "max", Limits.MAX_WIRES)) : Optional.empty();
        limitLabel.setText(wireLimit.orElse(""));
        limitLabel.setVisible(wireLimit.isPresent());
        limitLabel.setManaged(wireLimit.isPresent());
    }

    /** The eye icon of the translucent toggle: open and accented while the mode is on. */
    private void syncTranslucentButton() {
        boolean on = translucentButton.isSelected();
        translucentButton.setGraphic(new FontIcon(on ? MaterialDesignE.EYE : MaterialDesignE.EYE_OUTLINE));
        translucentButton.getStyleClass().remove("accent");
        if (on) {
            translucentButton.getStyleClass().add("accent");
        }
    }

    /** Short circuits, violations and the content table below the schematic. */
    private void rebuildLower() {
        EditorModel.Analysis analysis = model.analysisProperty().get();
        PanelContent content = analysis.content();
        lower.getChildren().clear();
        lower.setPadding(new Insets(4));
        Describer describer = new Describer(content, messages::get);

        VBox circuits = new VBox(4);
        circuits.setId("shortCircuits");
        if (analysis.shortCircuits().isEmpty()) {
            Label ok = new Label(messages.get("panels.view.noShortCircuits"));
            ok.getStyleClass().add("success-text");
            circuits.getChildren().add(ok);
        } else {
            Label heading = new Label(messages.get("panels.view.shortCircuitsHeading", "n",
                    analysis.shortCircuits().size()));
            heading.getStyleClass().addAll("title-4", "error-text");
            circuits.getChildren().add(heading);
            for (var group : analysis.shortCircuits()) {
                Describer.GroupView groupView = describer.describeShortCircuit(group);
                Button show = new Button(messages.get("panels.view.showOnDiagram"));
                show.setOnAction(e -> model.focusGroup(group.wireIds()));
                Label text = new Label(messages.get("panels.view.shortCircuitGroup", "sources",
                        String.join("; ", groupView.sources()), "n", groupView.wires().size(), "wires",
                        String.join(", ", groupView.wires())));
                text.setWrapText(true);
                // the button keeps its text; the long description wraps in the remaining width
                show.setMinWidth(Region.USE_PREF_SIZE);
                text.setMinWidth(0);
                HBox.setHgrow(text, Priority.ALWAYS);
                HBox row = new HBox(8, show, text);
                row.setAlignment(Pos.CENTER_LEFT);
                circuits.getChildren().add(row);
            }
        }
        Label scope = new Label(messages.get("panels.view.shortCircuitScope"));
        scope.getStyleClass().add("muted");
        circuits.getChildren().add(scope);
        lower.getChildren().add(circuits);

        if (!analysis.violations().isEmpty()) {
            VBox list = new VBox(3);
            list.setId("violations");
            Label heading = new Label(messages.get("editor.violations", "n", analysis.violations().size()));
            heading.getStyleClass().addAll("title-4", "error-text");
            Label note = new Label(messages.get("panels.view.violationsHighlighted"));
            note.getStyleClass().add("muted");
            list.getChildren().addAll(heading, note);
            for (Violation violation : analysis.violations()) {
                Optional<ItemRef> item = ViolationItems.resolve(content, violation.path());
                String text = messages.describe(violation);
                if (item.isPresent()) {
                    ItemRef ref = item.get();
                    Hyperlink link = new Hyperlink(text);
                    link.setWrapText(true);
                    link.setOnAction(e -> {
                        // the list may be older than the content: an item that is gone is ignored
                        if (model.session().exists(ref)) {
                            model.select(ref);
                            view.reveal(ref);
                        }
                    });
                    list.getChildren().add(link);
                } else {
                    Label label = new Label(violation.path() + " — " + text);
                    label.setWrapText(true);
                    list.getChildren().add(label);
                }
            }
            lower.getChildren().add(list);
        }

        Button toggle = new Button(messages.get(showTable ? "panels.view.hideTable" : "panels.view.showTable"));
        toggle.setId("toggleSummary");
        toggle.setOnAction(e -> {
            showTable = !showTable;
            rebuildLower();
        });
        lower.getChildren().add(toggle);
        if (showTable) {
            lower.getChildren().add(new SummaryView(messages, content, analysis.shortCircuits()));
        }
    }

    // ---- scene, keys, fullscreen ----

    private void attach(Scene scene) {
        if (attachedScene != null) {
            attachedScene.removeEventFilter(KeyEvent.KEY_PRESSED, shortcuts);
        }
        if (attachedWindow != null) {
            attachedWindow.removeEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, closeGuard);
            attachedWindow = null;
        }
        if (attachedStage != null) {
            attachedStage.fullScreenProperty().removeListener(fullscreenListener);
            attachedStage = null;
        }
        attachedScene = scene;
        if (scene != null) {
            scene.addEventFilter(KeyEvent.KEY_PRESSED, shortcuts);
            if (scene.getWindow() != null) {
                attachedWindow = scene.getWindow();
                attachedWindow.addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, closeGuard);
                if (attachedWindow instanceof Stage stage) {
                    attachedStage = stage;
                    stage.fullScreenProperty().addListener(fullscreenListener);
                }
            }
        }
        syncFullscreen();
    }

    /** True while the focus is in a control that takes the keys itself (text, select, check box). */
    private static boolean inFormControl(Scene scene) {
        Node focus = scene.getFocusOwner();
        return focus instanceof TextInputControl || focus instanceof ComboBoxBase<?> || focus instanceof CheckBox
                || focus instanceof RadioButton;
    }

    /** Ctrl+Z / Ctrl+Shift+Z / Ctrl+Y, Delete, Backspace and Esc; ignored while focus is in a form control. */
    private void onKey(KeyEvent e) {
        if (model == null || attachedScene == null) {
            return;
        }
        if (e.getCode() == KeyCode.ESCAPE) {
            if (model.drawingProperty().get() != null) {
                model.cancelDrawing();
                e.consume();
            }
            return;
        }
        if ((e.isControlDown() || e.isMetaDown()) && e.getCode() == KeyCode.S) {
            // the accelerators of Save / Save as run after this filter and need the typed value committed
            commitPendingEdit();
            return;
        }
        if (inFormControl(attachedScene)) {
            return;
        }
        if (e.getCode() == KeyCode.BACK_SPACE && model.drawingProperty().get() != null) {
            model.removeLastBend();
            e.consume();
            return;
        }
        boolean mod = e.isControlDown() || e.isMetaDown();
        if (mod && e.getCode() == KeyCode.Z && !e.isShiftDown()) {
            model.undo();
            e.consume();
        } else if (mod && ((e.getCode() == KeyCode.Z && e.isShiftDown()) || e.getCode() == KeyCode.Y)) {
            model.redo();
            e.consume();
        } else if ((e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE)
                && model.selectionProperty().get() != null && !model.readOnly()) {
            model.deleteSelected();
            e.consume();
        }
    }

    private void toggleFullscreen() {
        if (attachedStage != null) {
            attachedStage.setFullScreen(!attachedStage.isFullScreen());
        }
        syncFullscreen();
    }

    /** The toggle, its icon and tooltip follow the window's full-screen state. */
    private void syncFullscreen() {
        if (fullscreenButton == null) {
            return;
        }
        boolean full = attachedStage != null && attachedStage.isFullScreen();
        fullscreenButton.setDisable(attachedStage == null);
        fullscreenButton.setSelected(full);
        fullscreenButton.setGraphic(new FontIcon(full ? MaterialDesignF.FULLSCREEN_EXIT : MaterialDesignF.FULLSCREEN));
        fullscreenButton.setTooltip(new Tooltip(messages.get(full ? "editor.header.exitFullscreen"
                : "editor.header.fullscreen")));
    }

    private void onCloseRequest(WindowEvent e) {
        if (!confirmLeave()) {
            e.consume();
        }
    }

    @Override
    public boolean confirmLeave() {
        commitPendingEdit();
        if (sessionDropped || model == null || model.readOnly() || !model.dirtyProperty().get()) {
            return true;
        }
        ButtonType leave = new ButtonType(messages.get("editor.leave"), ButtonBar.ButtonData.OK_DONE);
        ButtonType stay = new ButtonType(messages.get("editor.stay"), ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, messages.get("panels.view.leaveConfirm"), leave, stay);
        alert.setHeaderText(null);
        if (root.getScene() != null) {
            alert.initOwner(root.getScene().getWindow());
        }
        return alert.showAndWait().orElse(stay) == leave;
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void dispose() {
        disposed = true;
        attach(null);
        if (view != null) {
            view.dispose();
        }
        if (model != null) {
            model.stopTimers();
            model.paletteProperty().unbind();
            if (phases != null) {
                model.phaseModeProperty().unbindBidirectional(phases);
            }
            if (translucent != null) {
                model.translucentProperty().unbindBidirectional(translucent);
            }
            if (model.dirtyProperty().get() && !model.readOnly() && !sessionDropped) {
                panels.keep(model.panelId(), model.session());
            }
        }
    }
}
