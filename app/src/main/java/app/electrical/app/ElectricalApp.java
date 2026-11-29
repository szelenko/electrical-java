package app.electrical.app;

import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.DataDirectory;
import app.electrical.core.storage.PanelStore;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.SettingsFile;
import app.electrical.app.settings.SettingsModel;
import java.net.URL;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** The desktop application: loads the local panel storage off the FX thread and shows the main window. */
public final class ElectricalApp extends Application {

    private static final double WIDTH = 1280;
    private static final double HEIGHT = 800;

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
        MainView view = new MainView(messages, background, appearance, settings.addElementPhasesProperty(),
                settings.translucentProperty(), settings.addElementSizeProperty(), new Documentation(getHostServices(), background));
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
        background.run(() -> {
            PanelStore opened = PanelStore.open(DataDirectory.resolve());
            store = opened;
            return opened;
        }, view::storeReady, view::storeFailed);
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
