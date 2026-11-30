package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataBackupTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:15:30Z");

    @TempDir
    Path data;

    @BeforeEach
    void seed() throws IOException {
        Files.writeString(data.resolve("a.json"), "{\"a\":1}");
        Files.writeString(data.resolve("settings.properties"), "language=uk\n");
        Files.createDirectories(data.resolve("sub"));
        Files.writeString(data.resolve("sub/nested.json"), "{}");
        Files.writeString(data.resolve(".lock"), "");
        Files.writeString(data.resolve("a.json.tmp"), "partial");
        Files.writeString(data.resolve("sub/x.tmp"), "partial");
    }

    private static List<String> entries(Path zip) throws IOException {
        try (ZipFile file = new ZipFile(zip.toFile())) {
            return file.stream().map(ZipEntry::getName).sorted().toList();
        }
    }

    private List<String> backupNames() throws IOException {
        try (Stream<Path> files = Files.list(data.resolve("backups"))) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void theZipHoldsPanelsAndSettingsButNotLockTempFilesOrOldBackups() throws IOException {
        Files.createDirectories(data.resolve("backups"));
        Files.writeString(data.resolve("backups/electrical-backup-20200101-000000.zip"), "old");

        Path zip = DataBackup.create(data, NOW);

        assertThat(entries(zip)).containsExactly("a.json", "settings.properties", "sub/nested.json");
        try (ZipFile file = new ZipFile(zip.toFile())) {
            assertThat(new String(file.getInputStream(file.getEntry("a.json")).readAllBytes(), StandardCharsets.UTF_8))
                    .isEqualTo("{\"a\":1}");
        }
    }

    @Test
    void theNameCarriesTheUtcTimeAndTheFileIsInTheBackupsFolder() throws IOException {
        Path zip = DataBackup.create(data, NOW);

        assertThat(zip).isEqualTo(data.resolve("backups/electrical-backup-20261130-101530.zip")).isRegularFile();
    }

    @Test
    void noTemporaryFileRemainsAfterABackup() throws IOException {
        DataBackup.create(data, NOW);

        assertThat(backupNames()).containsExactly("electrical-backup-20261130-101530.zip");
    }

    @Test
    void onlyTheFiveNewestBackupsAreKept() throws IOException {
        for (int i = 0; i < 8; i++) {
            DataBackup.create(data, NOW.plus(Duration.ofMinutes(i)));
        }

        assertThat(backupNames()).containsExactly("electrical-backup-20261130-101830.zip",
                "electrical-backup-20261130-101930.zip", "electrical-backup-20261130-102030.zip",
                "electrical-backup-20261130-102130.zip", "electrical-backup-20261130-102230.zip");
    }

    @Test
    void pruningKeepsFiveAndLeavesOtherFilesAlone() throws IOException {
        Files.createDirectories(data.resolve("backups"));
        Files.writeString(data.resolve("backups/notes.txt"), "mine");
        List<Instant> times = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            times.add(NOW.plus(Duration.ofHours(i)));
        }
        for (Instant time : times) {
            DataBackup.create(data, time);
        }

        List<String> names = backupNames();

        assertThat(names).contains("notes.txt");
        assertThat(names.stream().filter(n -> n.endsWith(".zip"))).hasSize(5)
                .first().isEqualTo("electrical-backup-20261130-121530.zip");
        assertThat(names).doesNotContain("electrical-backup-20261130-101530.zip", "electrical-backup-20261130-111530.zip");
    }

    @Test
    void anEmptyDataDirectoryGivesAnEmptyZip() throws IOException {
        Path empty = data.resolve("fresh");
        Files.createDirectories(empty);

        Path zip = DataBackup.create(empty, NOW);

        assertThat(entries(zip)).isEmpty();
    }

    @Test
    void aBackupIntoAnUnusableFolderFailsWithAnIoError() throws IOException {
        Files.writeString(data.resolve("backups"), "a file, not a folder");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> DataBackup.create(data, NOW)).isInstanceOf(IOException.class);
    }
}
