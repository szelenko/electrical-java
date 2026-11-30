package app.electrical.app.update;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

/**
 * The backup at the first start of a new version. An upgrade can happen without this application (apt, the setup run by
 * hand, a replaced AppImage), so the running version is compared with the one recorded in the settings; it runs before the
 * storage is opened, so no panel is touched yet.
 */
public final class StartupBackup {

    private StartupBackup() {
    }

    /**
     * Whether a backup is due: the version differs from the recorded one. With nothing recorded (first run of a version that
     * knows this setting) only existing panels are worth a backup. An unknown running version never triggers one.
     */
    static boolean due(String lastRunVersion, String currentVersion, boolean hasPanels) {
        if (currentVersion.isBlank() || currentVersion.equals(lastRunVersion)) {
            return false;
        }
        return !lastRunVersion.isBlank() || hasPanels;
    }

    /** Makes the backup when {@link #due} says so; the file, or empty when none was needed. */
    public static Optional<Path> run(Path dataDirectory, String lastRunVersion, String currentVersion, Instant now)
            throws IOException {
        if (!due(lastRunVersion, currentVersion, hasPanels(dataDirectory))) {
            return Optional.empty();
        }
        return Optional.of(DataBackup.create(dataDirectory, now));
    }

    /** A panel is a {@code <id>.json} file directly in the data directory. */
    private static boolean hasPanels(Path dataDirectory) throws IOException {
        if (!Files.isDirectory(dataDirectory)) {
            return false;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dataDirectory, "*.json")) {
            return files.iterator().hasNext();
        }
    }
}
