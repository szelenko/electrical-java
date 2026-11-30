package app.electrical.app.update;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.DataDirectory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.LongProperty;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * The update dialogs and the sequence behind them: check (off the FX thread), "a new version" dialog, download with
 * a cancellable progress dialog and checksum verification, data backup, then the install step of the installation
 * type. The network is touched only by the {@link Transport}; this class is the JavaFX glue and holds no rules of its own.
 */
public final class UpdateFlow {

    private final Messages messages;
    private final HostServices host;
    private final Background background;
    private final BooleanProperty autoCheck;
    private final LongProperty lastCheck;
    private final String currentVersion;
    private final InstallType installType = InstallDetector.detect();
    /** Created at the first request: an application that never checks never builds an HTTP client. */
    private Transport transport;
    private Supplier<Window> owner = () -> null;
    private BooleanSupplier confirmExit = () -> true;
    /** True from the start of a check until the whole flow ends (nothing to install, declined, failed, cancelled, exited). */
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();

    /** @param background the storage worker: the backup runs on it, in order with the writes of the panels */
    public UpdateFlow(Messages messages, HostServices host, Background background, BooleanProperty autoCheck,
                      LongProperty lastCheck, String currentVersion) {
        this.messages = messages;
        this.host = host;
        this.background = background;
        this.autoCheck = autoCheck;
        this.lastCheck = lastCheck;
        this.currentVersion = currentVersion;
    }

    /** True while a check or an update is in progress (the menu item is disabled meanwhile). */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    private Transport transport() {
        if (transport == null) {
            transport = new HttpTransport(currentVersion);
        }
        return transport;
    }

    private void finish() {
        busy.set(false);
    }

    /**
     * Connects the flow to the main window.
     *
     * @param owner       the window that owns the dialogs
     * @param confirmExit asks about unsaved changes before the application exits; false cancels the exit
     */
    public void bind(Supplier<Window> owner, BooleanSupplier confirmExit) {
        this.owner = owner;
        this.confirmExit = confirmExit;
    }

    /** The silent check at startup: only when enabled and at least a day after the last one; errors are ignored. */
    public void checkAtStartup() {
        if (CheckSchedule.isDue(autoCheck.get(), lastCheck.get(), Instant.now())) {
            check(false);
        }
    }

    /** The "Check for updates" action: tells the result in every case. */
    public void checkManually() {
        check(true);
    }

    // ---- check ----

    private void check(boolean manual) {
        if (busy.get()) {
            return;
        }
        Optional<SemVer> current = SemVer.parse(currentVersion);
        if (current.isEmpty()) {
            if (manual) {
                alert(Alert.AlertType.WARNING, messages.get("update.versionUnknown"));
            }
            return;
        }
        busy.set(true);
        Transport used = transport();
        work(() -> new UpdateChecker(used, current.get()).check(), found -> {
            // only an answer from GitHub counts: an offline start must not suppress the check for a day
            lastCheck.set(Instant.now().getEpochSecond());
            if (found.isPresent()) {
                showAvailable(found.get(), current.get());
            } else {
                finish();
                if (manual) {
                    alert(Alert.AlertType.INFORMATION, messages.get("update.upToDate", "version", current.get().toString()));
                }
            }
        }, failure -> {
            finish();
            if (manual) {
                boolean limited = failure instanceof UpdateException update && update.kind() == UpdateException.Kind.RATE_LIMITED;
                alert(Alert.AlertType.WARNING, messages.get(limited ? "update.error.rate_limited" : "update.checkFailed"));
            }
        });
    }

    private void showAvailable(Release release, SemVer current) {
        boolean installable = installType.assetName(release.version()).map(release.assets()::containsKey).orElse(false)
                && release.assets().containsKey(UpdateDownload.CHECKSUM_ASSET);
        ButtonType primary = new ButtonType(messages.get(installable ? "update.install" : "update.openPage"), ButtonData.OK_DONE);
        ButtonType later = new ButtonType(messages.get("update.later"), ButtonData.CANCEL_CLOSE);
        Alert dialog = new Alert(Alert.AlertType.NONE, "", primary, later);
        dialog.initOwner(owner.get());
        dialog.setTitle(messages.get("update.availableTitle"));
        dialog.getDialogPane().setId("updateDialog");
        Label summary = new Label(messages.get("update.available", "current", current.toString(), "version", release.version().toString()));
        summary.setWrapText(true);
        VBox content = new VBox(10, summary);
        if (!installable) {
            Label manual = new Label(messages.get(installType == InstallType.OTHER ? "update.manualOnly" : "update.noFile"));
            manual.setWrapText(true);
            content.getChildren().add(manual);
        }
        Label notesHeading = new Label(messages.get("update.notes"));
        TextArea notes = new TextArea(release.notes().isBlank() ? messages.get("update.noNotes") : release.notes());
        notes.setEditable(false);
        notes.setWrapText(true);
        notes.setPrefRowCount(12);
        notes.setPrefColumnCount(60);
        content.getChildren().addAll(notesHeading, notes);
        dialog.getDialogPane().setContent(content);
        boolean accepted = dialog.showAndWait().filter(primary::equals).isPresent();
        if (accepted && installable) {
            download(release);
            return;
        }
        if (accepted) {
            openPage(release);
        }
        finish();
    }

    private void openPage(Release release) {
        try {
            host.showDocument(release.pageUrl());
        } catch (RuntimeException e) {
            alert(Alert.AlertType.WARNING, messages.get("update.openFailed", "url", release.pageUrl()));
        }
    }

    // ---- download ----

    private void download(Release release) {
        Transport used = transport();
        AtomicReference<Path> directoryOfTask = new AtomicReference<>();
        Task<Path> task = new Task<>() {
            @Override
            protected Path call() throws Exception {
                Path directory = Files.createTempDirectory("electrical-update-");
                directoryOfTask.set(directory);
                try {
                    Path file = UpdateDownload.fetch(release, installType, used, directory, new DownloadProgress() {
                        @Override
                        public void update(long done, long total) {
                            updateProgress(done, total);
                        }

                        @Override
                        public boolean cancelled() {
                            return isCancelled();
                        }
                    });
                    if (isCancelled()) {
                        // cancelled while the checksum was computed: nobody will use the file
                        throw new UpdateException(UpdateException.Kind.CANCELLED, "Cancelled");
                    }
                    return file;
                } catch (IOException | RuntimeException e) {
                    deleteTree(directory);
                    throw e;
                }
            }
        };
        ProgressBar bar = new ProgressBar();
        bar.setPrefWidth(380);
        bar.progressProperty().bind(task.progressProperty());
        Label text = new Label(messages.get("update.downloading", "version", release.version().toString()));
        Dialog<Void> progress = new Dialog<>();
        progress.initOwner(owner.get());
        progress.setTitle(messages.get("update.availableTitle"));
        progress.getDialogPane().setId("updateProgress");
        progress.getDialogPane().setContent(new VBox(10, text, bar));
        progress.getDialogPane().getButtonTypes().add(new ButtonType(messages.get("common.cancel"), ButtonData.CANCEL_CLOSE));
        // closing the dialog (Cancel) stops the download; on a finished task this does nothing
        progress.setOnHidden(e -> task.cancel());
        task.setOnSucceeded(e -> {
            progress.close();
            afterDownload(task.getValue());
        });
        task.setOnFailed(e -> {
            progress.close();
            finish();
            error(task.getException());
        });
        task.setOnCancelled(e -> {
            progress.close();
            Path directory = directoryOfTask.get();
            if (directory != null) {
                deleteTree(directory);
            }
            finish();
        });
        progress.show();
        Thread thread = new Thread(task, "electrical-update");
        thread.setDaemon(true);
        thread.start();
    }

    private void afterDownload(Path file) {
        switch (installType) {
            case APP_IMAGE -> installAppImage(file);
            case WINDOWS -> installWindows(file);
            case DEB -> offerPackage(file, false);
            case OTHER -> {
                discard(file);
                finish();
            }
        }
    }

    // ---- install steps ----
    // Order of every step: the data backup runs under a modal "Preparing" window (nothing can be edited meanwhile), then
    // the unsaved changes are asked about, then the program is started and the application exits at once.

    private void installWindows(Path setup) {
        prepare(UpdateFlow::backup, backup -> {
            if (!confirmExit.getAsBoolean()) {
                discard(setup);
                finish();
                return;
            }
            try {
                // the setup waits for this process to end; the file stays in the temporary folder (it is in use)
                SystemActions.startWindowsSetup(setup);
                Platform.exit();
            } catch (IOException e) {
                discard(setup);
                finish();
                error(e);
            }
        }, failure -> {
            discard(setup);
            finish();
            error(failure);
        });
    }

    private void installAppImage(Path downloaded) {
        Path target = Path.of(System.getenv("APPIMAGE"));
        prepare(() -> {
            backup();
            AppImageReplacer.replace(downloaded, target);
            return target;
        }, replaced -> {
            discard(downloaded);
            // the update is installed: busy stays set (no second update of the same running copy) until the restart
            ButtonType restart = new ButtonType(messages.get("update.restartNow"), ButtonData.OK_DONE);
            ButtonType later = new ButtonType(messages.get("update.later"), ButtonData.CANCEL_CLOSE);
            Alert done = new Alert(Alert.AlertType.NONE, messages.get("update.installedAppImage"), restart, later);
            done.initOwner(owner.get());
            done.setTitle(messages.get("update.availableTitle"));
            done.getDialogPane().setId("updateRestart");
            if (done.showAndWait().filter(restart::equals).isPresent() && confirmExit.getAsBoolean()) {
                try {
                    SystemActions.relaunchAppImage(replaced);
                    Platform.exit();
                } catch (IOException e) {
                    error(e);
                }
            }
        }, failure -> {
            discard(downloaded);
            finish();
            error(failure);
        });
    }

    /** Offers the package: the system installer is opened and the application exits, or the command is shown. */
    private void offerPackage(Path deb, boolean openFailed) {
        String command = DebCommand.install(deb);
        ButtonType open = new ButtonType(messages.get("update.openInstaller"), ButtonData.OK_DONE);
        ButtonType later = new ButtonType(messages.get("update.later"), ButtonData.CANCEL_CLOSE);
        Alert dialog = new Alert(Alert.AlertType.NONE, "", open, later);
        dialog.initOwner(owner.get());
        dialog.setTitle(messages.get("update.availableTitle"));
        dialog.getDialogPane().setId("updatePackage");
        Label explanation = new Label(messages.get("update.packageHelp"));
        explanation.setWrapText(true);
        TextField field = new TextField(command);
        field.setEditable(false);
        HBox.setHgrow(field, Priority.ALWAYS);
        Button copy = new Button(messages.get("update.copyCommand"));
        copy.setOnAction(e -> {
            ClipboardContent clip = new ClipboardContent();
            clip.putString(command);
            Clipboard.getSystemClipboard().setContent(clip);
        });
        VBox content = new VBox(10);
        if (openFailed) {
            Label failed = new Label(messages.get("update.openInstallerFailed"));
            failed.setWrapText(true);
            failed.getStyleClass().add("error-text");
            failed.setId("updateOpenFailed");
            content.getChildren().add(failed);
        }
        content.getChildren().addAll(explanation, new HBox(8, field, copy));
        content.setPadding(new Insets(0));
        dialog.getDialogPane().setContent(content);
        if (dialog.showAndWait().filter(open::equals).isEmpty()) {
            discard(deb);
            finish();
            return;
        }
        prepare(UpdateFlow::backup, backup -> {
            if (!confirmExit.getAsBoolean()) {
                discard(deb);
                finish();
                return;
            }
            boolean opened;
            try {
                opened = SystemActions.openPackage(deb);
            } catch (IOException e) {
                opened = false;
            }
            if (opened) {
                // the installer reads the file after this process has ended: it stays in the temporary folder
                Platform.exit();
            } else {
                offerPackage(deb, true);
            }
        }, failure -> {
            discard(deb);
            finish();
            error(failure);
        });
    }

    /** Backs up the panels and settings (before anything is replaced); a failure stops the update. */
    private static Path backup() throws IOException {
        return DataBackup.create(DataDirectory.resolve(), Instant.now());
    }

    // ---- helpers ----

    /**
     * Runs {@code job} on the storage worker (in order with the panel writes) under a modal window without buttons, so no
     * edit is possible until the job is done; the callbacks run on the FX thread after the window is closed.
     */
    private <T> void prepare(Callable<T> job, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        Stage window = new Stage();
        window.initOwner(owner.get());
        window.initModality(Modality.APPLICATION_MODAL);
        window.setTitle(messages.get("update.availableTitle"));
        window.setOnCloseRequest(e -> e.consume());
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(32, 32);
        Label text = new Label(messages.get("update.preparing"));
        HBox box = new HBox(12, spinner, text);
        box.setPadding(new Insets(20));
        box.setId("updatePreparing");
        window.setScene(new Scene(box));
        window.setResizable(false);
        window.show();
        background.run(job, value -> {
            window.close();
            onSuccess.accept(value);
        }, failure -> {
            window.close();
            onFailure.accept(failure);
        });
    }

    /** Runs {@code job} on its own thread as a {@link Task}; the callbacks run on the FX thread. */
    private static <T> void work(Callable<T> job, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return job.call();
            }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> onFailure.accept(task.getException()));
        Thread thread = new Thread(task, "electrical-update");
        thread.setDaemon(true);
        thread.start();
    }

    private void error(Throwable failure) {
        if (failure instanceof UpdateException update && update.kind() == UpdateException.Kind.CANCELLED) {
            return;
        }
        String name = UpdateErrors.name(failure);
        alert(Alert.AlertType.ERROR, messages.get("update.error." + name, "reason", UpdateErrors.reason(failure)));
    }

    private void alert(Alert.AlertType type, String text) {
        Alert alert = new Alert(type, text, new ButtonType(messages.get("common.close"), ButtonData.CANCEL_CLOSE));
        alert.initOwner(owner.get());
        alert.setHeaderText(null);
        alert.setTitle(messages.get("update.availableTitle"));
        alert.getDialogPane().setId("updateMessage");
        alert.show();
    }

    /** Removes the downloaded file and its temporary folder. */
    private static void discard(Path file) {
        Path folder = file.getParent();
        if (folder != null && folder.getFileName().toString().startsWith("electrical-update-")) {
            deleteTree(folder);
        }
    }

    private static void deleteTree(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException e) {
            // a leftover in the temporary folder is harmless
        }
    }
}
