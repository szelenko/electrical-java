package app.electrical.app.editor;

import app.electrical.app.Background;
import app.electrical.app.export.ExportDialog;
import app.electrical.app.i18n.Messages;
import app.electrical.app.panels.PanelsModel;
import app.electrical.app.panels.Screen;
import app.electrical.app.panels.StoreErrors;
import app.electrical.core.editor.EditorSession;
import app.electrical.core.editor.ItemRef;
import app.electrical.core.editor.ViolationItems;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.SchematicPalette;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.WireColour;
import app.electrical.core.pdf.PageGeometry;
import app.electrical.core.summary.Describer;
import app.electrical.core.validation.Violation;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.IntegerProperty;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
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
 * The panel editor screen: header with save / export / view actions, the toolbar, the interactive schematic, the
 * properties panel, short circuits, violations and the content table. Editing state lives in {@link EditorModel};
 * unsaved work survives leaving the screen (like the web editor) so a language switch or a return keeps it.
 */
public final class EditorScreen implements Screen {

    /** Sessions with unsaved changes of panels that were left, by panel id. */
    private static final Map<String, EditorSession> KEPT = new HashMap<>();
    private static final double SHORT_CIRCUIT_AREA_HEIGHT = 190;

    private record Loaded(StoredPanel stored, EditorModel.Analysis analysis, EditorModel.Snapshot snapshot) {
    }

    private final Messages messages;
    private final PanelsModel panels;
    private final Background background;
    private final Runnable back;
    private final ObjectBinding<SchematicPalette> palette;
    private final IntegerProperty phases;
    private final BorderPane root = new BorderPane();
    private final Button backButton;
    private final EventHandler<KeyEvent> shortcuts = this::onKey;
    private final EventHandler<WindowEvent> closeGuard = this::onCloseRequest;
    private EditorModel model;
    private SchematicView view;
    private Scene attachedScene;
    private Window attachedWindow;
    private boolean enteredFullscreen;

    // controls updated from the model
    private Button saveButton;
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
     * @param palette the schematic colours of the active theme (null: light)
     * @param phases  the persisted phase mode of the add-element dialog, 1 or 3 (null: not persisted)
     */
    public EditorScreen(Messages messages, PanelsModel panels, Background background, String panelId, Runnable back,
                        ObjectBinding<SchematicPalette> palette, IntegerProperty phases) {
        this.messages = messages;
        this.panels = panels;
        this.background = background;
        this.back = back;
        this.palette = palette;
        this.phases = phases;
        root.setId("editorScreen");
        root.setPadding(new Insets(8, 12, 8, 12));
        backButton = new Button(messages.get("editor.backToList"), new FontIcon(MaterialDesignA.ARROW_LEFT));
        backButton.setId("backButton");
        backButton.setOnAction(e -> back.run());
        root.setTop(new HBox(8, backButton));
        root.setCenter(new Label(messages.get("common.loading")));
        root.sceneProperty().addListener((o, was, now) -> attach(now));
        panels.load(panelId, stored -> compute(messages, stored), this::render, failure -> {
            Label error = new Label(StoreErrors.describe(messages, failure));
            error.getStyleClass().add("error-text");
            error.setId("errorMessage");
            root.setCenter(error);
        });
    }

    /** Runs off the FX thread: the analysis and the drawing of the stored content. */
    private static Loaded compute(Messages messages, StoredPanel stored) {
        PanelContent content = stored.panel().content();
        EditorModel.Analysis analysis = EditorModel.Analysis.of(content);
        return new Loaded(stored, analysis, EditorModel.snapshotOf(messages, content, analysis.shortCircuitWires()));
    }

    // ---- building ----

    private void render(Loaded loaded) {
        StoredPanel stored = loaded.stored();
        EditorSession session = KEPT.remove(stored.id());
        if (session == null || session.readOnly() != stored.isTrashed()) {
            session = new EditorSession(stored.panel().content(), stored.isTrashed());
        }
        model = new EditorModel(messages, background, stored, session, loaded.analysis(), loaded.snapshot());
        if (phases != null) {
            model.phaseModeProperty().set(phases.get());
            model.phaseModeProperty().bindBidirectional(phases);
        }
        view = new SchematicView(model);
        view.setId("schematicView");
        if (palette != null) {
            view.paletteProperty().bind(palette);
        }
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

        for (var property : new javafx.beans.Observable[] {model.dirtyProperty(), model.canUndoProperty(),
                model.canRedoProperty(), model.undoLabelProperty(), model.redoLabelProperty(),
                model.selectionProperty(), model.snapshotProperty(), model.drawingProperty(),
                model.phaseModeProperty(), model.savingProperty(), model.translucentProperty()}) {
            property.addListener(o -> updateControls());
        }
        model.analysisProperty().addListener(o -> rebuildLower());
        model.snapshotProperty().addListener(o -> rebuildLower());
        updateControls();
        rebuildLower();
        attach(root.getScene());
    }

    private Node header() {
        Label name = new Label(model.stored().name());
        name.getStyleClass().add("title-2");
        name.setId("editorPanelName");
        saveButton = new Button(messages.get("common.save"), new FontIcon(MaterialDesignF.FLOPPY));
        saveButton.setId("saveButton");
        saveButton.getStyleClass().add("accent");
        saveButton.setOnAction(e -> model.save(panels, null, null));
        dirtyLabel = new Label();
        dirtyLabel.setId("dirtyLabel");
        Button export = new Button(messages.get("editor.export.button"), new FontIcon(MaterialDesignF.FILE_PDF_BOX));
        export.setId("exportPdfButton");
        Label status = new Label();
        status.setId("exportStatus");
        export.setOnAction(e -> openExport(status));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(10, backButton, name);
        if (model.readOnly()) {
            Label trash = new Label(messages.get("panels.view.inTrash"));
            trash.getStyleClass().add("muted");
            row.getChildren().add(trash);
        }
        row.getChildren().add(spacer);
        if (!model.readOnly()) {
            row.getChildren().addAll(dirtyLabel, saveButton);
        }
        row.getChildren().addAll(export, status);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void openExport(Label status) {
        StoredPanel saved = model.stored();
        PanelContent content = saved.panel().content();
        PageGeometry.Size size = PageGeometry.drawingSize(
                Terminals.viewBounds(PanelLayout.compute(content), content.wires()));
        ExportDialog.SaveFirst saveFirst = model.dirtyProperty().get() && !model.readOnly()
                ? (onSaved, onFailed) -> model.save(panels, onSaved::accept, () -> onFailed.accept(""))
                : null;
        new ExportDialog(messages, root.getScene().getWindow(), saved, size, saveFirst, status::setText).show();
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
        deleteButton.setTooltip(new Tooltip(messages.get("editor.toolbar.deleteSelectedTitle")));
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
        colourBox.setDisable(model.readOnly());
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
        sectionBox.setDisable(model.readOnly());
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
        addElement.setOnAction(e -> new AddElementDialog(model, root.getScene().getWindow()).showAndWait());

        translucentButton = new ToggleButton(null, new FontIcon(MaterialDesignE.EYE_OUTLINE));
        translucentButton.setId("translucentToggle");
        translucentButton.setTooltip(new Tooltip(messages.get("editor.toolbar.translucentTitle")));
        translucentButton.selectedProperty().bindBidirectional(model.translucentProperty());
        fullscreenButton = new ToggleButton(null, new FontIcon(MaterialDesignF.FULLSCREEN));
        fullscreenButton.setId("fullscreenToggle");
        fullscreenButton.setOnAction(e -> toggleFullscreen());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(6, undoButton, redoButton, deleteButton, new Separator(javafx.geometry.Orientation.VERTICAL),
                new Label(messages.get("editor.toolbar.wireColour")), colourBox,
                new Label(messages.get("editor.toolbar.wireCrossSection")), sectionBox, limitLabel, spacer,
                addRail, addInput, addOutput, addElement, translucentButton, fullscreenButton);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setId("editorToolbar");
        return row;
    }

    private Button addButton(String id, org.kordamp.ikonli.Ikon icon, String labelKey, String titleKey,
                             Runnable action, EditorModel.Add what) {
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
        saveButton.setDisable(!model.dirtyProperty().get() || model.savingProperty().get() || readOnly);
        saveButton.setText(messages.get(model.savingProperty().get() ? "panels.view.saving" : "common.save"));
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
        undoButton.setTooltip(new Tooltip(undo));
        undoButton.setDisable(!drawing && !model.canUndoProperty().get());
        redoButton.setTooltip(new Tooltip(model.redoLabelProperty().get() != null
                ? messages.get("editor.toolbar.redoWith", "label", messages.get(model.redoLabelProperty().get()))
                : messages.get("editor.toolbar.nothingToRedo")));
        redoButton.setDisable(drawing || !model.canRedoProperty().get());
        deleteButton.setDisable(model.selectionProperty().get() == null || readOnly);
        for (Button b : new Button[] {addRail, addInput, addOutput}) {
            String[] data = (String[]) b.getUserData();
            Optional<String> reason = model.reason(EditorModel.Add.valueOf(data[1]));
            b.setDisable(reason.isPresent());
            b.setTooltip(new Tooltip(reason.orElse(messages.get(data[0]))));
        }
        Optional<String> elementReason = model.readOnly() ? Optional.of(messages.get("editor.readOnly"))
                : Optional.empty();
        addElement.setDisable(elementReason.isPresent());
        addElement.setTooltip(new Tooltip(elementReason.orElse(messages.get("editor.header.addElement"))));
        Optional<String> wireLimit = !readOnly && model.content().wires().size() >= app.electrical.core.model.Limits.MAX_WIRES
                ? Optional.of(messages.get("editor.reason.wireLimit", "max", app.electrical.core.model.Limits.MAX_WIRES))
                : Optional.empty();
        limitLabel.setText(wireLimit.orElse(""));
        limitLabel.setVisible(wireLimit.isPresent());
        limitLabel.setManaged(wireLimit.isPresent());
        boolean full = fullscreenButton.isSelected();
        fullscreenButton.setTooltip(new Tooltip(messages.get(full ? "editor.header.exitFullscreen"
                : "editor.header.fullscreen")));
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
                Describer.GroupView view2 = describer.describeShortCircuit(group);
                Button show = new Button(messages.get("panels.view.showOnDiagram"));
                show.setOnAction(e -> model.focusGroup(group.wireIds()));
                Label text = new Label(messages.get("panels.view.shortCircuitGroup", "sources",
                        String.join("; ", view2.sources()), "n", view2.wires().size(), "wires",
                        String.join(", ", view2.wires())));
                text.setWrapText(true);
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
                    Hyperlink link = new Hyperlink(text);
                    link.setWrapText(true);
                    link.setOnAction(e -> {
                        model.select(item.get());
                        view.reveal(item.get());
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
        attachedScene = scene;
        if (scene != null) {
            scene.addEventFilter(KeyEvent.KEY_PRESSED, shortcuts);
            if (scene.getWindow() != null) {
                attachedWindow = scene.getWindow();
                attachedWindow.addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, closeGuard);
            }
        }
    }

    private static boolean inTextField(Scene scene) {
        Node focus = scene.getFocusOwner();
        return focus instanceof TextInputControl || focus instanceof ComboBox<?>;
    }

    /** Ctrl+Z / Ctrl+Shift+Z / Ctrl+Y, Delete, Backspace and Esc; ignored while focus is in a form field. */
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
        if (inTextField(attachedScene)) {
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
        if (root.getScene() != null && root.getScene().getWindow() instanceof Stage stage) {
            boolean target = !stage.isFullScreen();
            stage.setFullScreen(target);
            enteredFullscreen = target;
            fullscreenButton.setSelected(target);
            fullscreenButton.setGraphic(new FontIcon(target ? MaterialDesignF.FULLSCREEN_EXIT : MaterialDesignF.FULLSCREEN));
            updateControls();
        } else {
            fullscreenButton.setSelected(false);
        }
    }

    private void onCloseRequest(WindowEvent e) {
        if (!confirmLeave()) {
            e.consume();
        }
    }

    @Override
    public boolean confirmLeave() {
        if (model == null || model.readOnly() || !model.dirtyProperty().get()) {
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
        attach(null);
        if (view != null) {
            view.dispose();
        }
        if (model != null) {
            model.stopTimers();
            if (phases != null) {
                model.phaseModeProperty().unbindBidirectional(phases);
            }
            if (model.dirtyProperty().get() && !model.readOnly()) {
                KEPT.put(model.panelId(), model.session());
            }
        }
        if (enteredFullscreen && root.getScene() != null && root.getScene().getWindow() instanceof Stage stage) {
            stage.setFullScreen(false);
        }
    }
}
