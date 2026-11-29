package app.electrical.app.export;

import app.electrical.app.i18n.Messages;
import app.electrical.app.i18n.Texts;
import app.electrical.app.panels.Confirm;
import app.electrical.core.geometry.PanelLayout;
import app.electrical.core.geometry.Terminals;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.pdf.Orientation;
import app.electrical.core.pdf.PageGeometry;
import app.electrical.core.pdf.Paper;
import app.electrical.core.pdf.PdfFileName;
import app.electrical.core.validation.PanelValidator;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * PDF export of the SAVED panel: paper and orientation (A3 pre-selected for a large drawing), then a file chooser and
 * the generation off the FX thread. With unsaved changes the user chooses between «save and export» and «export the
 * saved version» (like the web dialog). The drawing size, the scale and the paper suggestion always come from the
 * saved content; after «save and export» saved the panel, the dialog continues with the new saved content. A saved
 * panel with validation errors cannot be exported (the web edition can never save or export such a panel).
 */
public final class ExportDialog extends Dialog<Void> {

    /** Saves the editor's pending changes; exactly one callback is called on the FX thread. */
    @FunctionalInterface
    public interface SaveFirst {
        void save(Consumer<StoredPanel> onSaved, Consumer<String> onFailed);
    }

    private final Messages messages;
    private final Window owner;
    private final Consumer<String> onDone;
    private final SaveFirst saveFirst;
    private final ToggleGroup paperGroup = new ToggleGroup();
    private final ToggleGroup orientationGroup = new ToggleGroup();
    private final Label scale = new Label();
    private final Label suggestA3;
    private final Label unsavedNote;
    private final Label invalidNote;
    private final Label error = new Label();
    private final HBox working = new HBox(8);
    private final ButtonType saveAndExportType;
    private final Button cancelButton;
    private final Button exportButton;
    private final Button saveButton;
    /** The saved panel the export is about; replaced after «save and export». */
    private StoredPanel current;
    private PageGeometry.Size drawingSize;
    private boolean unsaved;
    private boolean valid;
    private boolean busy;

    /**
     * @param saved     the saved panel
     * @param saveFirst present when the editor has unsaved changes
     * @param onDone    told the user-facing success message, on the FX thread
     */
    public ExportDialog(Messages messages, Window owner, StoredPanel saved, SaveFirst saveFirst,
                        Consumer<String> onDone) {
        this.messages = messages;
        this.owner = owner;
        this.onDone = onDone;
        this.saveFirst = saveFirst;
        this.current = saved;
        this.unsaved = saveFirst != null;
        this.suggestA3 = note("exportSuggestA3", "editor.export.suggestA3", false);
        this.unsavedNote = note("exportUnsaved", "editor.export.unsaved", true);
        this.invalidNote = note("exportInvalid", "editor.export.invalid", true);
        initOwner(owner);
        setTitle(messages.get("editor.export.title"));
        ButtonType cancel = new ButtonType(messages.get("common.cancel"), ButtonData.CANCEL_CLOSE);
        ButtonType export = new ButtonType(exportText(), unsaved ? ButtonData.OTHER : ButtonData.OK_DONE);
        saveAndExportType = new ButtonType(messages.get("editor.export.saveAndExport"), ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(cancel, export);
        if (unsaved) {
            getDialogPane().getButtonTypes().add(saveAndExportType);
        }
        cancelButton = (Button) getDialogPane().lookupButton(cancel);
        exportButton = (Button) getDialogPane().lookupButton(export);
        exportButton.setId("exportPdfStart");
        saveButton = unsaved ? (Button) getDialogPane().lookupButton(saveAndExportType) : null;

        VBox content = new VBox(10);
        content.getChildren().addAll(
                choice(messages.get("editor.export.paper"), paperGroup, Paper.values(), Paper.A4, Paper::name),
                choice(messages.get("editor.export.orientation"), orientationGroup, Orientation.values(),
                        Orientation.PORTRAIT, o -> messages.get(o == Orientation.PORTRAIT
                                ? "editor.export.portrait" : "editor.export.landscape")),
                scale, suggestA3, unsavedNote, invalidNote);
        scale.setId("exportScale");
        error.setId("exportError");
        error.setWrapText(true);
        error.getStyleClass().add("error-text");
        hide(error);
        ProgressBar progress = new ProgressBar();
        working.getChildren().addAll(progress, new Label(messages.get("editor.export.working")));
        hide(working);
        content.getChildren().addAll(error, working);
        content.setPrefWidth(420);
        getDialogPane().setContent(content);
        paperGroup.selectedToggleProperty().addListener((o, was, now) -> updateScale());
        orientationGroup.selectedToggleProperty().addListener((o, was, now) -> updateScale());
        showSavedPanel();

        exportButton.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            chooseAndExport();
        });
        if (saveButton != null) {
            saveButton.addEventFilter(ActionEvent.ACTION, event -> {
                event.consume();
                saveThenExport();
            });
        }
        setOnCloseRequest(event -> {
            if (busy) {
                event.consume();
            }
        });
    }

    /**
     * @param drawingSize ignored: the size is computed from the saved panel (kept for the editor's call until it
     *                    uses the constructor without it)
     */
    public ExportDialog(Messages messages, Window owner, StoredPanel saved, PageGeometry.Size drawingSize,
                        SaveFirst saveFirst, Consumer<String> onDone) {
        this(messages, owner, saved, saveFirst, onDone);
    }

    private Label note(String id, String key, boolean error) {
        Label label = new Label(messages.get(key));
        label.setId(id);
        label.setWrapText(true);
        if (error) {
            label.getStyleClass().add("error-text");
        }
        return label;
    }

    private static void hide(Node node) {
        node.setVisible(false);
        node.setManaged(false);
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private String exportText() {
        return messages.get(unsaved ? "editor.export.exportSaved" : "editor.export.export");
    }

    private <T> HBox choice(String title, ToggleGroup group, T[] values, T selected, Function<T, String> text) {
        HBox row = new HBox(12, new Label(title));
        for (T value : values) {
            RadioButton radio = new RadioButton(text.apply(value));
            radio.setToggleGroup(group);
            radio.setUserData(value);
            radio.setSelected(value == selected);
            row.getChildren().add(radio);
        }
        return row;
    }

    private static void select(ToggleGroup group, Object value) {
        for (Toggle toggle : group.getToggles()) {
            if (toggle.getUserData() == value) {
                toggle.setSelected(true);
            }
        }
    }

    private Paper paper() {
        return (Paper) paperGroup.getSelectedToggle().getUserData();
    }

    private Orientation orientation() {
        return (Orientation) orientationGroup.getSelectedToggle().getUserData();
    }

    /** Takes the size, the suggested paper, the validity and the buttons from the current saved panel. */
    private void showSavedPanel() {
        PanelContent content = current.panel().content();
        drawingSize = PageGeometry.drawingSize(Terminals.viewBounds(PanelLayout.compute(content), content.wires()));
        PageGeometry.Suggestion suggestion = PageGeometry.suggest(drawingSize);
        select(paperGroup, suggestion.paper());
        select(orientationGroup, suggestion.orientation());
        show(suggestA3, suggestion.paper() == Paper.A3);
        show(unsavedNote, unsaved);
        valid = PanelValidator.validate(current.panel()).isEmpty();
        show(invalidNote, !valid);
        exportButton.setText(exportText());
        updateScale();
        updateButtons();
    }

    private void updateScale() {
        if (paperGroup.getSelectedToggle() == null || orientationGroup.getSelectedToggle() == null) {
            return;
        }
        double value = PageGeometry.of(paper(), orientation()).scale(drawingSize);
        scale.setText(messages.get("editor.export.scale", "paper", paper().name(),
                "ratio", PageGeometry.formatScale(value)));
    }

    private void updateButtons() {
        cancelButton.setDisable(busy);
        exportButton.setDisable(busy || !valid);
        if (saveButton != null) {
            saveButton.setDisable(busy);
        }
    }

    private void setBusy(boolean value) {
        busy = value;
        updateButtons();
        show(working, value);
        if (value) {
            hide(error);
        }
        resize();
    }

    private void showError(String text) {
        error.setText(text);
        show(error, true);
        resize();
    }

    private void resize() {
        if (getDialogPane().getScene() != null) {
            getDialogPane().getScene().getWindow().sizeToScene();
        }
    }

    private void saveThenExport() {
        setBusy(true);
        saveFirst.save(saved -> {
            current = saved;
            unsaved = false;
            getDialogPane().getButtonTypes().remove(saveAndExportType);
            showSavedPanel();
            chooseAndExport();
        }, failure -> {
            setBusy(false);
            showError(messages.get("editor.export.saveFailed"));
        });
    }

    /** Asks for the target file, then generates the PDF of the current saved panel in the background. */
    private void chooseAndExport() {
        StoredPanel panel = current;
        ZonedDateTime now = ZonedDateTime.now();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(messages.get("editor.export.chooseFile"));
        chooser.setInitialFileName(PdfFileName.of(panel.name(), now));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(messages.get("editor.export.pdfFiles"), "*.pdf"));
        Window window = owner != null ? owner : getDialogPane().getScene().getWindow();
        File file = chooser.showSaveDialog(window);
        if (file == null) {
            setBusy(false);
            return;
        }
        Path target = withPdfExtension(file.toPath());
        // the chooser asked about an existing file only under the name the user typed
        if (!target.equals(file.toPath()) && Files.exists(target)
                && !Confirm.ask(messages, window, messages.get("common.overwriteConfirm", "name",
                        target.getFileName().toString()), messages.get("common.replace"))) {
            setBusy(false);
            return;
        }
        setBusy(true);
        Paper paper = paper();
        Orientation orientation = orientation();
        // the texts are taken here, on the FX thread; the export thread never touches Messages
        Texts texts = messages.texts();
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                PdfExporter.export(target, panel, paper, orientation, texts, now);
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            setBusy(false);
            close();
            onDone.accept(messages.get("editor.export.done", "name", target.getFileName().toString()));
        });
        task.setOnFailed(e -> {
            setBusy(false);
            showError(messages.get("editor.export.failed"));
        });
        // not a daemon: closing the application waits for a write in progress instead of killing it half way
        new Thread(task, "electrical-pdf").start();
    }

    private static Path withPdfExtension(Path path) {
        String name = path.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? path : path.resolveSibling(name + ".pdf");
    }
}
