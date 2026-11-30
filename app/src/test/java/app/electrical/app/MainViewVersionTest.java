package app.electrical.app;

import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import app.electrical.app.settings.Appearance;
import app.electrical.app.settings.ThemeChoice;
import app.electrical.app.settings.WindowSize;
import java.lang.reflect.Constructor;
import java.util.concurrent.atomic.AtomicReference;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** The version line at the bottom of the main window: present with a version, no node at all without one. */
@ExtendWith(ApplicationExtension.class)
class MainViewVersionTest {

    @Start
    void start(Stage stage) {
        // the FX toolkit only
    }

    @Test
    void withAKnownVersionTheLineShowsVersionAndCommit(FxRobot robot) {
        Messages messages = new Messages();
        AtomicReference<MainView> view = new AtomicReference<>();
        Background background = new Background();

        onFx(robot, () -> view.set(new MainView(messages, new Background(), new Appearance(new SimpleObjectProperty<>(
                ThemeChoice.DEFAULT)), new SimpleIntegerProperty(1), new SimpleBooleanProperty(false),
                new SimpleObjectProperty<>(WindowSize.UNSET), new Documentation(null, new Background()),
                new app.electrical.app.update.UpdateFlow(messages, null, background, new SimpleBooleanProperty(false),
                        new javafx.beans.property.SimpleLongProperty(0), ""), new SimpleBooleanProperty(false))));

        AppVersion version = AppVersion.load();
        Label line = (Label) view.get().lookup("#versionLine");
        assertThat(line).isNotNull();
        assertThat(view.get().getBottom()).isSameAs(line);
        String expected = version.commit().isEmpty()
                ? messages.get("footer.version", "version", version.version())
                : messages.get("footer.versionCommit", "version", version.version(), "commit", version.commit());
        assertThat(line.getText()).isEqualTo(expected).contains(version.version());
    }

    @Test
    void withoutAVersionResourceTheMainViewHasNoVersionNode(FxRobot robot) throws Exception {
        ClassLoader loader = new AppVersionTest.WithoutVersionResource();
        Object[] view = new Object[1];
        Exception[] failure = new Exception[1];

        onFx(robot, () -> {
            try {
                view[0] = mainView(loader);
            } catch (Exception e) {
                failure[0] = e;
            }
        });

        assertThat(failure[0]).isNull();
        BorderPane pane = (BorderPane) view[0];
        assertThat(pane.getClass().getClassLoader()).isSameAs(loader);
        assertThat(pane.getBottom()).isNull();
        assertThat(pane.lookup("#versionLine")).isNull();
        // the rest of the window is still built
        assertThat(pane.lookup("#navigation")).isNotNull();
    }

    private static Object mainView(ClassLoader loader) throws Exception {
        Object messages = loader.loadClass("app.electrical.app.i18n.Messages").getDeclaredConstructor().newInstance();
        Class<?> backgroundType = loader.loadClass("app.electrical.app.Background");
        Object background = backgroundType.getDeclaredConstructor().newInstance();
        Object choice = loader.loadClass("app.electrical.app.settings.ThemeChoice").getField("DEFAULT").get(null);
        Object appearance = loader.loadClass("app.electrical.app.settings.Appearance")
                .getConstructor(ObjectProperty.class).newInstance(new SimpleObjectProperty<>(choice));
        Class<?> documentationType = loader.loadClass("app.electrical.app.Documentation");
        Constructor<?> documentationConstructor = documentationType.getDeclaredConstructor(
                javafx.application.HostServices.class, backgroundType);
        documentationConstructor.setAccessible(true);
        Object documentation = documentationConstructor.newInstance(null, background);
        Object size = loader.loadClass("app.electrical.app.settings.WindowSize").getField("UNSET").get(null);
        Class<?> updateFlowType = loader.loadClass("app.electrical.app.update.UpdateFlow");
        Constructor<?> flowConstructor = updateFlowType.getConstructor(loader.loadClass("app.electrical.app.i18n.Messages"),
                javafx.application.HostServices.class, backgroundType, BooleanProperty.class,
                javafx.beans.property.LongProperty.class, String.class);
        Object updates = flowConstructor.newInstance(messages, null, background, new SimpleBooleanProperty(true),
                new javafx.beans.property.SimpleLongProperty(0), "");
        Class<?> mainViewType = loader.loadClass("app.electrical.app.MainView");
        Constructor<?> constructor = mainViewType.getDeclaredConstructor(
                loader.loadClass("app.electrical.app.i18n.Messages"), backgroundType,
                loader.loadClass("app.electrical.app.settings.Appearance"), IntegerProperty.class,
                BooleanProperty.class, ObjectProperty.class, documentationType, updateFlowType, BooleanProperty.class);
        constructor.setAccessible(true);
        IntegerProperty phases = new SimpleIntegerProperty(1);
        BooleanProperty translucent = new SimpleBooleanProperty(false);
        return constructor.newInstance(messages, background, appearance, phases, translucent,
                new SimpleObjectProperty<>(size), documentation, updates, new SimpleBooleanProperty(true));
    }
}
