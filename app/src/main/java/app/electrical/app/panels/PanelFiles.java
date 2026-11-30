package app.electrical.app.panels;

import app.electrical.app.i18n.Messages;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * The file actions of the File menu: import one panel file, back up all panels to a zip bundle and restore from one.
 * The choosers and confirmations live here; the storage calls are the {@link PanelsModel} ones (a failure is the
 * model's screen error).
 */
public final class PanelFiles {

    private static final String ZIP_EXTENSION = ".zip";

    private final Messages messages;
    private final PanelsModel model;
    private final Supplier<Window> owner;

    public PanelFiles(Messages messages, PanelsModel model, Supplier<Window> owner) {
        this.messages = messages;
        this.model = model;
        this.owner = owner;
    }

    /** Asks for one panel file (*.json) and imports it as a new panel; {@code onImported} gets the new panel's id. */
    public void importPanel(Consumer<String> onImported) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(messages.get("panels.import"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(messages.get("panels.fileFilter"), "*.json"));
        File file = chooser.showOpenDialog(owner.get());
        if (file == null) {
            return;
        }
        model.importPanel(file.toPath(), messages.get("panels.importSuffix"), panel -> onImported.accept(panel.id()));
    }

    /** Asks for a zip bundle and imports every panel in it; the summary dialog lists the result. */
    public void restore() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(messages.get("menu.file.backup.restore"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(messages.get("panels.zipFilter"), "*.zip"));
        File file = chooser.showOpenDialog(owner.get());
        if (file == null) {
            return;
        }
        Window window = owner.get();
        model.importAll(List.of(file.toPath()), messages.get("panels.importSuffix"),
                items -> new ImportSummaryDialog(messages, window, items).show());
    }

    /** Asks where to write the bundle of all active panels and writes it. */
    public void exportAll() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(messages.get("panels.exportAll.chooseFile"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(messages.get("panels.zipFilter"), "*.zip"));
        chooser.setInitialFileName("electrical-panels-" + LocalDate.now() + ZIP_EXTENSION);
        File file = chooser.showSaveDialog(owner.get());
        if (file == null) {
            return;
        }
        Path target = confirmedTarget(messages, owner.get(), file.toPath(), ZIP_EXTENSION);
        if (target != null) {
            model.exportAll(target);
        }
    }

    private static boolean hasExtension(Path path, String extension) {
        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension);
    }

    /**
     * The chosen file with {@code extension} appended when missing, or null when that name exists and the user
     * declines to replace it (the chooser asked about an existing file only under the name the user typed).
     */
    static Path confirmedTarget(Messages messages, Window owner, Path chosen, String extension) {
        Path target = hasExtension(chosen, extension) ? chosen
                : chosen.resolveSibling(chosen.getFileName().toString() + extension);
        if (!target.equals(chosen) && Files.exists(target)
                && !Confirm.ask(messages, owner, messages.get("common.overwriteConfirm",
                        "name", target.getFileName().toString()), messages.get("common.replace"))) {
            return null;
        }
        return target;
    }
}
