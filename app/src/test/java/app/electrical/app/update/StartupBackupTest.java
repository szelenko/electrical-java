package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartupBackupTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:15:30Z");

    @TempDir
    Path data;

    @Test
    void aChangedVersionIsDueWithOrWithoutPanels() {
        assertThat(StartupBackup.due("1.0.0", "1.1.0", true)).isTrue();
        assertThat(StartupBackup.due("1.0.0", "1.1.0", false)).isTrue();
        assertThat(StartupBackup.due("1.1.0", "1.0.0", true)).isTrue();
    }

    @Test
    void theSameVersionIsNotDue() {
        assertThat(StartupBackup.due("1.1.0", "1.1.0", true)).isFalse();
    }

    @Test
    void nothingRecordedIsDueOnlyWithExistingPanels() {
        assertThat(StartupBackup.due("", "1.1.0", true)).isTrue();
        assertThat(StartupBackup.due("", "1.1.0", false)).isFalse();
    }

    @Test
    void aBlankDevelopmentVersionIsNeverDue() {
        assertThat(StartupBackup.due("", "", true)).isFalse();
        assertThat(StartupBackup.due("1.0.0", "", true)).isFalse();
        assertThat(StartupBackup.due("1.0.0", "  ", true)).isFalse();
    }

    @Test
    void anUpgradeWithPanelsMakesABackup() throws IOException {
        Files.writeString(data.resolve("p.json"), "{}");

        assertThat(StartupBackup.run(data, "1.0.0", "1.1.0", NOW)).hasValueSatisfying(zip -> assertThat(zip).isRegularFile());
    }

    @Test
    void nothingRecordedAndNoPanelsMakesNoBackup() throws IOException {
        Files.writeString(data.resolve("settings.properties"), "x=1");

        assertThat(StartupBackup.run(data, "", "1.1.0", NOW)).isEmpty();
        assertThat(data.resolve("backups")).doesNotExist();
    }

    @Test
    void nothingRecordedWithPanelsMakesABackup() throws IOException {
        Files.writeString(data.resolve("p.json"), "{}");

        assertThat(StartupBackup.run(data, "", "1.1.0", NOW)).isPresent();
    }

    @Test
    void aMissingDataDirectoryMeansNoPanelsAndNoBackup() throws IOException {
        assertThat(StartupBackup.run(data.resolve("none"), "", "1.1.0", NOW)).isEmpty();
    }

    @Test
    void theSameVersionMakesNoBackup() throws IOException {
        Files.writeString(data.resolve("p.json"), "{}");

        assertThat(StartupBackup.run(data, "1.1.0", "1.1.0", NOW)).isEmpty();
    }

    @Test
    void aFailedBackupThrowsSoTheVersionStaysUnrecorded() throws IOException {
        Files.writeString(data.resolve("p.json"), "{}");
        Files.writeString(data.resolve("backups"), "a file blocks the folder");

        assertThatThrownBy(() -> StartupBackup.run(data, "1.0.0", "1.1.0", NOW)).isInstanceOf(IOException.class);
    }
}
