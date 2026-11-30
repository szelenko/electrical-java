package app.electrical.app;

import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.DataDirectory;
import app.electrical.core.storage.PanelStore;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.SettingsFile;
import app.electrical.app.settings.SettingsModel;
import app.electrical.app.update.StartupBackup;
import app.electrical.app.update.UpdateFlow;
import java.net.URL;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** The desktop application: loads the local panel storage off the FX thread and shows the main window. */
public final class ElectricalApp extends Application {

    private static final double WIDTH = 1280;
    private static final double HEIGHT = 800;

    static {
        // the update check goes through the proxy of the system (desktop settings, WPAD); read when the first proxy selector is made
        if (System.getProperty("java.net.useSystemProxies") == null) {
            System.setProperty("java.net.useSystemProxies", "true");
        }
    }

    /** The opened storage and whether the startup backup of a changed version is settled (made, or not needed). */
    private record Started(PanelStore store, boolean backupSettled) {
    }

    private final Background background = new Background();
    /** Set on the worker thread when the storage is opened; closed (lock released) on exit. */
    private volatile PanelStore store;

    @Override
    public void start(Stage stage) {
        // a small file read on the FX thread: the first frame already has the stored theme and language
        SettingsModel settings = new SettingsModel(new SettingsFile(settingsDirectory()), background);
        Messages messages = new Messages();
        messages.setLocale(settings.languageProperty().get());
        messages.localeProperty().addListener((o, was, now) -> settings.languageProperty().set(now));
        Appearance appearance = new Appearance(settings.themeProperty());
        String version = AppVersion.load().version();
        UpdateFlow updates = new UpdateFlow(messages, getHostServices(), background, settings.autoUpdateCheckProperty(),
                settings.lastUpdateCheckProperty(), version);
        MainView view = new MainView(messages, background, appearance, settings.addElementPhasesProperty(),
                settings.translucentProperty(), settings.addElementSizeProperty(), new Documentation(getHostServices(), background),
                updates, settings.autoUpdateCheckProperty());
        appearance.attach(view);
        Scene scene = new Scene(view, WIDTH, HEIGHT);
        URL css = ElectricalApp.class.getResource("app.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        stage.titleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                () -> messages.get("app.title"), messages.localeProperty()));
        for (String size : new String[] {"32", "64", "256"}) {
            var icon = ElectricalApp.class.getResourceAsStream("icons/electrical-" + size + ".png");
            if (icon != null) {
                stage.getIcons().add(new javafx.scene.image.Image(icon));
            }
        }
        stage.setScene(scene);
        stage.show();
        updates.checkAtStartup();
        String lastRunVersion = settings.lastRunVersionProperty().get();
        background.run(() -> {
            Path directory = DataDirectory.resolve();
            // an upgrade by any means (apt, the setup, a replaced AppImage) is backed up before the storage is touched
            boolean settled = true;
            try {
                StartupBackup.run(directory, lastRunVersion, version, Instant.now());
            } catch (IOException | RuntimeException e) {
                // the application still starts; the next start tries again because the version stays unrecorded
                System.err.println("Backup at startup failed: " + e);
                settled = false;
            }
            PanelStore opened = PanelStore.open(directory);
            store = opened;
            return new Started(opened, settled);
        }, started -> {
            if (started.backupSettled() && !version.isBlank()) {
                settings.lastRunVersionProperty().set(version);
            }
            view.storeReady(started.store());
        }, view::storeFailed);
    }

    /** The data directory, or null when it cannot be resolved (the storage then reports the failure). */
    private static Path settingsDirectory() {
        try {
            return DataDirectory.resolve();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    @Override
    public void stop() {
        background.shutdown();
        PanelStore opened = store;
        if (opened != null) {
            opened.close();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
