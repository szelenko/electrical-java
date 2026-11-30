package app.electrical.app.settings;

import static app.electrical.app.testing.Fx.await;
import static app.electrical.app.testing.Fx.onFx;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.Background;
import app.electrical.app.i18n.Messages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import javafx.stage.Stage;

/** The observable settings: loaded at start, every change is saved on the background worker. */
@ExtendWith(ApplicationExtension.class)
class SettingsModelTest {

    @TempDir
    Path dir;

    @Start
    void start(Stage stage) {
        // the FX toolkit is needed for the background callbacks
    }

    private SettingsModel model() {
        return new SettingsModel(new SettingsFile(dir), new Background());
    }

    private AppSettings saved() {
        return new SettingsFile(dir).load();
    }

    @Test
    void itStartsWithTheStoredValues(FxRobot robot) throws IOException {
        new SettingsFile(dir).save(new AppSettings(new ThemeChoice(ThemeMode.DARK, ThemePalette.GREEN), Messages.EN, 3,
                true, new WindowSize(640, 480), true, 0, ""));

        SettingsModel model = model();

        assertThat(model.themeProperty().get()).isEqualTo(new ThemeChoice(ThemeMode.DARK, ThemePalette.GREEN));
        assertThat(model.languageProperty().get()).isEqualTo(Messages.EN);
        assertThat(model.addElementPhasesProperty().get()).isEqualTo(3);
        assertThat(model.translucentProperty().get()).isTrue();
        assertThat(model.addElementSizeProperty().get()).isEqualTo(new WindowSize(640, 480));
    }

    @Test
    void withoutAFileItStartsWithTheDefaultsAndWritesNothing(FxRobot robot) {
        SettingsModel model = model();

        assertThat(model.themeProperty().get()).isEqualTo(ThemeChoice.DEFAULT);
        assertThat(model.addElementSizeProperty().get()).isEqualTo(WindowSize.UNSET);
        assertThat(dir.resolve(SettingsFile.NAME)).doesNotExist();
    }

    @Test
    void aThemeChangeIsSaved(FxRobot robot) throws Exception {
        SettingsModel model = model();

        onFx(robot, () -> model.themeProperty().set(new ThemeChoice(ThemeMode.LIGHT, ThemePalette.ORANGE)));

        await(() -> saved().theme().equals(new ThemeChoice(ThemeMode.LIGHT, ThemePalette.ORANGE)));
    }

    @Test
    void aLanguageChangeIsSaved(FxRobot robot) throws Exception {
        SettingsModel model = model();

        onFx(robot, () -> model.languageProperty().set(Messages.EN));

        await(() -> saved().language().equals(Messages.EN));
    }

    @Test
    void thePhaseModeAndTranslucentModeAreSaved(FxRobot robot) throws Exception {
        SettingsModel model = model();

        onFx(robot, () -> {
            model.addElementPhasesProperty().set(3);
            model.translucentProperty().set(true);
        });

        await(() -> saved().addElementPhases() == 3 && saved().translucent());
    }

    @Test
    void theAddElementSizeIsSavedWithBothSides(FxRobot robot) throws Exception {
        SettingsModel model = model();

        onFx(robot, () -> model.addElementSizeProperty().set(new WindowSize(777, 555)));

        await(() -> saved().addElementSize().equals(new WindowSize(777, 555)));
    }

    @Test
    void theLastOfSeveralQuickChangesWins(FxRobot robot) throws Exception {
        SettingsModel model = model();

        onFx(robot, () -> {
            model.themeProperty().set(new ThemeChoice(ThemeMode.DARK, ThemePalette.BLUE));
            model.themeProperty().set(new ThemeChoice(ThemeMode.DARK, ThemePalette.VIOLET));
            model.themeProperty().set(new ThemeChoice(ThemeMode.LIGHT, ThemePalette.GREEN));
        });

        await(() -> saved().theme().equals(new ThemeChoice(ThemeMode.LIGHT, ThemePalette.GREEN)));
    }

    @Test
    void aSettingIsNotRewrittenWhenNothingChangedItsValue(FxRobot robot) throws Exception {
        SettingsModel model = model();
        onFx(robot, () -> model.addElementPhasesProperty().set(3));
        await(() -> saved().addElementPhases() == 3);
        Files.delete(dir.resolve(SettingsFile.NAME));

        onFx(robot, () -> model.addElementPhasesProperty().set(3));

        assertThat(dir.resolve(SettingsFile.NAME)).doesNotExist();
    }

    // ---- errors ----

    @Test
    void aFailedSaveIsIgnoredAndTheValueStaysForTheSession(FxRobot robot) throws Exception {
        // the "directory" is a regular file, so the settings cannot be written
        Path blocker = dir.resolve("blocker");
        Files.writeString(blocker, "x");
        SettingsModel model = new SettingsModel(new SettingsFile(blocker), new Background());

        onFx(robot, () -> model.languageProperty().set(Messages.EN));
        // a later change still works on the same worker (it was not killed by the failure)
        onFx(robot, () -> model.translucentProperty().set(true));

        assertThat(model.languageProperty().get()).isEqualTo(Messages.EN);
        assertThat(model.translucentProperty().get()).isTrue();
        assertThat(Files.readString(blocker)).isEqualTo("x");
    }

    @Test
    void anUnknownDataDirectoryKeepsTheSettingsInMemoryOnly(FxRobot robot) {
        SettingsModel model = new SettingsModel(new SettingsFile(null), new Background());

        onFx(robot, () -> model.themeProperty().set(new ThemeChoice(ThemeMode.DARK, ThemePalette.BLUE)));

        assertThat(model.themeProperty().get().mode()).isEqualTo(ThemeMode.DARK);
    }

    @Test
    void itStartsWithTheStoredUpdateSettings(FxRobot robot) throws IOException {
        new SettingsFile(dir).save(new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1, false, WindowSize.UNSET, false, 42,
                "0.9.0"));

        SettingsModel model = model();

        assertThat(model.autoUpdateCheckProperty().get()).isFalse();
        assertThat(model.lastUpdateCheckProperty().get()).isEqualTo(42);
        assertThat(model.lastRunVersionProperty().get()).isEqualTo("0.9.0");
    }

    @Test
    void withoutAFileTheUpdateDefaultsApply(FxRobot robot) {
        SettingsModel model = model();

        assertThat(model.autoUpdateCheckProperty().get()).isTrue();
        assertThat(model.lastUpdateCheckProperty().get()).isZero();
        assertThat(model.lastRunVersionProperty().get()).isEmpty();
    }

    @Test
    void theUpdateSettingsAreSavedWhenTheyChange(FxRobot robot) throws Exception {
        SettingsModel model = model();

        onFx(robot, () -> {
            model.autoUpdateCheckProperty().set(false);
            model.lastUpdateCheckProperty().set(1_764_000_000L);
            model.lastRunVersionProperty().set("1.2.3");
        });

        await(() -> {
            AppSettings s = saved();
            return !s.autoUpdateCheck() && s.lastUpdateCheck() == 1_764_000_000L && s.lastRunVersion().equals("1.2.3");
        });
    }
}
