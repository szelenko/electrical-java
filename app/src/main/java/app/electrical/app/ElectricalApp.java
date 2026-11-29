package app.electrical.app;

import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.DataDirectory;
import app.electrical.core.storage.PanelStore;
import atlantafx.base.theme.PrimerLight;
import java.net.URL;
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
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
        Messages messages = new Messages();
        MainView view = new MainView(messages, background);
        Scene scene = new Scene(view, WIDTH, HEIGHT);
        URL css = ElectricalApp.class.getResource("app.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        stage.titleProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                () -> messages.get("app.title"), messages.localeProperty()));
        stage.setScene(scene);
        stage.show();
        background.run(() -> {
            PanelStore opened = PanelStore.open(DataDirectory.resolve());
            store = opened;
            return opened;
        }, view::storeReady, view::storeFailed);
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
