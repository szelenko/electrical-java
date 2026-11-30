package app.electrical.app.settings;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The settings file: round trip, defaults for missing or invalid values, and what is written to disk. */
class SettingsFileTest {

    @TempDir
    Path dir;

    private void write(String text) throws IOException {
        Files.writeString(dir.resolve(SettingsFile.NAME), text, StandardCharsets.UTF_8);
    }

    // ---- success ----

    @Test
    void everySettingSurvivesASaveAndLoadRoundTrip() throws IOException {
        AppSettings settings = new AppSettings(new ThemeChoice(ThemeMode.DARK, ThemePalette.VIOLET), Messages.EN, 3,
                true, new WindowSize(900, 640), true, 0, "");

        new SettingsFile(dir).save(settings);

        assertThat(new SettingsFile(dir).load()).isEqualTo(settings);
    }

    @Test
    void theAddElementSizeIsWrittenAsWidthAndHeightKeys() throws IOException {
        new SettingsFile(dir).save(new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1, false, new WindowSize(812, 577), true, 0, ""));

        String text = Files.readString(dir.resolve(SettingsFile.NAME));
        assertThat(text).contains("addElement.width=812").contains("addElement.height=577");
    }

    @Test
    void anUnsetAddElementSizeWritesNoSizeKeysAndLoadsAsUnset() throws IOException {
        new SettingsFile(dir).save(AppSettings.DEFAULT);

        assertThat(Files.readString(dir.resolve(SettingsFile.NAME))).doesNotContain("addElement.width")
                .doesNotContain("addElement.height");
        assertThat(new SettingsFile(dir).load().addElementSize()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void themeAndLanguageArePersistedByTheirNames() throws IOException {
        new SettingsFile(dir).save(new AppSettings(new ThemeChoice(ThemeMode.LIGHT, ThemePalette.ORANGE), Messages.EN,
                1, false, WindowSize.UNSET, true, 0, ""));

        String text = Files.readString(dir.resolve(SettingsFile.NAME));
        assertThat(text).contains("theme.mode=LIGHT").contains("theme.palette=ORANGE").contains("language=en");
    }

    @Test
    void aFileWithoutTheNewKeysLoadsTheDefaultsForThem() throws IOException {
        write("theme.mode=DARK\ntheme.palette=GREEN\nlanguage=en\naddElement.phases=3\neditor.translucent=true\n");

        AppSettings loaded = new SettingsFile(dir).load();

        assertThat(loaded.theme()).isEqualTo(new ThemeChoice(ThemeMode.DARK, ThemePalette.GREEN));
        assertThat(loaded.language()).isEqualTo(Messages.EN);
        assertThat(loaded.addElementPhases()).isEqualTo(3);
        assertThat(loaded.translucent()).isTrue();
        assertThat(loaded.addElementSize()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void anEmptyFileLoadsAllDefaults() throws IOException {
        write("");

        assertThat(new SettingsFile(dir).load()).isEqualTo(AppSettings.DEFAULT);
    }

    @Test
    void aSavedSettingsFileReplacesTheEarlierOneAndLeavesNoTempFiles() throws IOException {
        SettingsFile file = new SettingsFile(dir);
        file.save(AppSettings.DEFAULT);
        AppSettings second = new AppSettings(ThemeChoice.DEFAULT, Messages.EN, 3, true, new WindowSize(500, 400), true, 0, "");

        file.save(second);

        assertThat(file.load()).isEqualTo(second);
        try (var names = Files.list(dir)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly(SettingsFile.NAME);
        }
    }

    @Test
    void staleTempFilesOfACrashedSessionAreRemovedOnSave() throws IOException {
        Files.writeString(dir.resolve("settings.123.tmp"), "junk");
        Files.writeString(dir.resolve("other.txt"), "keep");

        new SettingsFile(dir).save(AppSettings.DEFAULT);

        assertThat(dir.resolve("settings.123.tmp")).doesNotExist();
        assertThat(dir.resolve("other.txt")).exists();
    }

    @Test
    void saveCreatesAMissingDirectory() throws IOException {
        Path nested = dir.resolve("a").resolve("b");

        new SettingsFile(nested).save(AppSettings.DEFAULT);

        assertThat(nested.resolve(SettingsFile.NAME)).isRegularFile();
    }

    // ---- errors / invalid values ----

    @Test
    void aMissingFileLoadsTheDefaults() {
        assertThat(new SettingsFile(dir).load()).isEqualTo(AppSettings.DEFAULT);
    }

    @Test
    void anUnknownDataDirectoryMeansDefaultsAndSavingDoesNothing() throws IOException {
        SettingsFile file = new SettingsFile(null);

        file.save(new AppSettings(ThemeChoice.DEFAULT, Messages.EN, 3, true, new WindowSize(1, 1), true, 0, ""));

        assertThat(file.load()).isEqualTo(AppSettings.DEFAULT);
    }

    @Test
    void aMalformedPropertiesFileLoadsTheDefaults() throws IOException {
        write("language=en\nbroken=\\u12\n");

        assertThat(new SettingsFile(dir).load()).isEqualTo(AppSettings.DEFAULT);
    }

    @Test
    void anUnknownThemeAndLanguageFallBackToTheDefaults() throws IOException {
        write("theme.mode=PURPLE\ntheme.palette=\nlanguage=de\n");

        AppSettings loaded = new SettingsFile(dir).load();

        assertThat(loaded.theme()).isEqualTo(ThemeChoice.DEFAULT);
        assertThat(loaded.language()).isEqualTo(Messages.UK);
    }

    @Test
    void aValidModeSurvivesAnInvalidPalette() throws IOException {
        write("theme.mode=DARK\ntheme.palette=nonsense\n");

        assertThat(new SettingsFile(dir).load().theme()).isEqualTo(new ThemeChoice(ThemeMode.DARK, ThemePalette.BLUE));
    }

    @Test
    void negativeSizesLoadAsUnset() throws IOException {
        write("addElement.width=-300\naddElement.height=-200\n");

        assertThat(new SettingsFile(dir).load().addElementSize()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void aSizeWithOnlyOneKeyLoadsAsUnset() throws IOException {
        write("addElement.width=800\n");

        assertThat(new SettingsFile(dir).load().addElementSize()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void nonNumericAndZeroSizesLoadAsUnset() throws IOException {
        write("addElement.width=wide\naddElement.height=0\n");

        assertThat(new SettingsFile(dir).load().addElementSize()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void aSizeBeyondTheIntRangeLoadsAsUnset() throws IOException {
        write("addElement.width=99999999999\naddElement.height=500\n");

        assertThat(new SettingsFile(dir).load().addElementSize()).isEqualTo(WindowSize.UNSET);
    }

    @Test
    void paddedNumbersAreAccepted() throws IOException {
        write("addElement.width= 700 \naddElement.height=\t450\n");

        assertThat(new SettingsFile(dir).load().addElementSize()).isEqualTo(new WindowSize(700, 450));
    }

    @Test
    void anUnsupportedPhaseModeMeansOnePhaseAndNonNumericToo() throws IOException {
        write("addElement.phases=7\n");
        assertThat(new SettingsFile(dir).load().addElementPhases()).isEqualTo(1);

        write("addElement.phases=three\n");
        assertThat(new SettingsFile(dir).load().addElementPhases()).isEqualTo(1);
    }

    @Test
    void translucentOtherThanTrueMeansOff() throws IOException {
        write("editor.translucent=yes\n");

        assertThat(new SettingsFile(dir).load().translucent()).isFalse();
    }

    @Test
    void theUpdateSettingsSurviveASaveAndLoadRoundTrip() throws IOException {
        AppSettings settings = new AppSettings(ThemeChoice.DEFAULT, Messages.EN, 1, false, WindowSize.UNSET, false,
                1_764_000_000L, "1.2.3");

        new SettingsFile(dir).save(settings);

        assertThat(new SettingsFile(dir).load()).isEqualTo(settings);
        String text = Files.readString(dir.resolve(SettingsFile.NAME));
        assertThat(text).contains("updates.autoCheck=false").contains("updates.lastCheck=1764000000")
                .contains("app.lastRunVersion=1.2.3");
    }

    @Test
    void aFileWithoutTheUpdateKeysMeansAutoCheckOnNeverCheckedAndNoRecordedVersion() throws IOException {
        Files.writeString(dir.resolve(SettingsFile.NAME), "language=en\n");

        AppSettings loaded = new SettingsFile(dir).load();

        assertThat(loaded.autoUpdateCheck()).isTrue();
        assertThat(loaded.lastUpdateCheck()).isZero();
        assertThat(loaded.lastRunVersion()).isEmpty();
    }

    @Test
    void theDefaultSettingsCheckForUpdates() {
        assertThat(AppSettings.DEFAULT.autoUpdateCheck()).isTrue();
        assertThat(AppSettings.DEFAULT.lastUpdateCheck()).isZero();
        assertThat(AppSettings.DEFAULT.lastRunVersion()).isEmpty();
    }

    @Test
    void anUnreadableLastCheckFallsBackToNever() throws IOException {
        Files.writeString(dir.resolve(SettingsFile.NAME), "updates.lastCheck=yesterday\nupdates.autoCheck=maybe\n");

        AppSettings loaded = new SettingsFile(dir).load();

        assertThat(loaded.lastUpdateCheck()).isZero();
        assertThat(loaded.autoUpdateCheck()).isTrue();
    }

    @Test
    void onlyTheWordFalseSwitchesTheAutoCheckOff() throws IOException {
        Files.writeString(dir.resolve(SettingsFile.NAME), "updates.autoCheck=false\n");

        assertThat(new SettingsFile(dir).load().autoUpdateCheck()).isFalse();
    }

    @Test
    void aNegativeLastCheckIsClampedAndTheRecordedVersionIsStripped() {
        AppSettings settings = new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1, false, WindowSize.UNSET, true, -5, "  1.0.0 ");

        assertThat(settings.lastUpdateCheck()).isZero();
        assertThat(settings.lastRunVersion()).isEqualTo("1.0.0");
        assertThat(new AppSettings(ThemeChoice.DEFAULT, Messages.UK, 1, false, WindowSize.UNSET, true, 0, null).lastRunVersion())
                .isEmpty();
    }
}
