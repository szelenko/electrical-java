package app.electrical.app.update;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.NoSuchFileException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A zip of the data directory (panels and settings) made before an update, in {@code <data dir>/backups}; the newest
 * {@value #KEEP} are kept. Names carry the UTC time, so they sort by time. The backups folder itself, the storage lock and temporary files are not included.
 */
public final class DataBackup {

    static final String FOLDER = "backups";
    static final int KEEP = 5;

    private static final String PREFIX = "electrical-backup-";
    private static final String SUFFIX = ".zip";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private DataBackup() {
    }

    /** Writes the backup (to a temporary file, then moved into place), removes the old ones and returns the file. */
    public static Path create(Path dataDirectory, Instant now) throws IOException {
        Path folder = dataDirectory.resolve(FOLDER);
        Files.createDirectories(folder);
        String name = PREFIX + STAMP.format(now) + SUFFIX;
        Path temp = Files.createTempFile(folder, ".backup-", ".part");
        try {
            try (OutputStream out = Files.newOutputStream(temp); ZipOutputStream zip = new ZipOutputStream(out)) {
                for (Path file : files(dataDirectory)) {
                    add(zip, dataDirectory, file);
                }
            }
            Durable.sync(temp);
            Path target = folder.resolve(name);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            prune(folder);
            return target;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** One file; a file that disappears meanwhile (a panel moved or rewritten by the storage) is skipped. */
    private static void add(ZipOutputStream zip, Path dataDirectory, Path file) throws IOException {
        byte[] content;
        try {
            content = Files.readAllBytes(file);
        } catch (NoSuchFileException e) {
            return;
        }
        zip.putNextEntry(new ZipEntry(dataDirectory.relativize(file).toString().replace('\\', '/')));
        zip.write(content);
        zip.closeEntry();
    }

    private static List<Path> files(Path dataDirectory) throws IOException {
        Path backups = dataDirectory.resolve(FOLDER);
        try (Stream<Path> walk = Files.walk(dataDirectory)) {
            return walk.filter(Files::isRegularFile)
                    .filter(file -> !file.startsWith(backups))
                    .filter(file -> !file.getFileName().toString().equals(".lock"))
                    .filter(file -> !file.getFileName().toString().endsWith(".tmp"))
                    .sorted().toList();
        }
    }

    /** Keeps the newest {@value #KEEP} backups (the names sort by time). */
    private static void prune(Path folder) throws IOException {
        List<Path> backups = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, PREFIX + "*" + SUFFIX)) {
            stream.forEach(backups::add);
        }
        Collections.sort(backups);
        for (int i = 0; i < backups.size() - KEEP; i++) {
            Files.deleteIfExists(backups.get(i));
        }
    }
}
