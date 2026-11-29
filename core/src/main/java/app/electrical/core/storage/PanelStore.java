package app.electrical.core.storage;

import app.electrical.core.format.PanelCodec;
import app.electrical.core.format.PanelFormatException;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.storage.PanelStoreException.Kind;
import app.electrical.core.validation.PanelNames;
import app.electrical.core.validation.PanelValidator;
import app.electrical.core.validation.Violation;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Local panel storage: one {@code <id>.json} file per panel in one directory (panel id = file name; the name is
 * a unique attribute, never a file name; trash state lives in the file's metadata). Writes are atomic (temp
 * file in the same directory, then an atomic move), so a crash never leaves a half-written panel.
 *
 * <p>Rules (mirror of the online backend, for one user): the name is normalised (trimmed, NFC) and must be
 * unique among panels that are not in the trash, case-insensitively; a panel in the trash may be renamed and
 * keeps its name, but cannot be restored while another active panel has that name. Saving refuses a panel
 * with violations and returns short circuits as a warning. Unreadable files never fail a listing: they come
 * back as {@link BrokenPanel}s.
 *
 * <p>The methods are synchronised within the process (one user, one running instance is assumed; two
 * processes sharing a directory are not coordinated). Call them off the UI thread.
 */
public final class PanelStore {

    /** Larger files are listed as {@link UnreadableReason#TOO_LARGE} instead of being read. */
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    private static final String EXTENSION = ".json";
    private static final Pattern ID = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");

    private final Path directory;
    private final Clock clock;

    private PanelStore(Path directory, Clock clock) {
        this.directory = directory;
        this.clock = clock;
    }

    /** Opens (and creates, if missing) the storage in {@code directory}. */
    public static PanelStore open(Path directory) throws IOException {
        return open(directory, Clock.systemUTC());
    }

    public static PanelStore open(Path directory, Clock clock) throws IOException {
        Files.createDirectories(directory);
        return new PanelStore(directory, clock);
    }

    public Path directory() {
        return directory;
    }

    // ---- reading ----

    /** Reads every panel file; never fails because of a single bad file, and never throws for bad content. */
    public synchronized PanelListing list() throws PanelStoreException {
        List<StoredPanel> active = new ArrayList<>();
        List<StoredPanel> trashed = new ArrayList<>();
        List<BrokenPanel> broken = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*" + EXTENSION)) {
            for (Path file : stream) {
                if (Files.isRegularFile(file)) {
                    files.add(file);
                }
            }
        } catch (IOException e) {
            throw PanelStoreException.io("The data directory cannot be read: " + directory, e);
        }
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            try {
                StoredPanel stored = read(file);
                (stored.isTrashed() ? trashed : active).add(stored);
            } catch (PanelStoreException e) {
                broken.add(new BrokenPanel(fileName, e.reason().orElse(UnreadableReason.IO_ERROR), e.getMessage()));
            }
        }
        active.sort(Comparator.comparing((StoredPanel p) -> p.metadata().updatedAt())
                .thenComparing(StoredPanel::id).reversed());
        trashed.sort(Comparator.comparing((StoredPanel p) -> p.metadata().trashedAt().orElseThrow())
                .thenComparing(StoredPanel::id).reversed());
        broken.sort(Comparator.comparing(BrokenPanel::fileName));
        return new PanelListing(active, trashed, broken);
    }

    /** Loads one panel (active or trashed). */
    public synchronized StoredPanel load(String id) throws PanelStoreException {
        Path file = existing(id);
        return read(file);
    }

    // ---- mutations ----

    /** Creates a panel with the default content (one input cable). */
    public synchronized StoredPanel create(String rawName) throws PanelStoreException {
        String name = checkedName(rawName);
        requireNameFree(name, null);
        StoredPanel stored = new StoredPanel(new Panel(UUID.randomUUID().toString(), name, NewPanel.content()),
                PanelMetadata.created(clock.instant()));
        refuseViolations(stored.panel());
        write(stored);
        return stored;
    }

    /** Renames a panel; a panel in the trash may be renamed without the uniqueness check. */
    public synchronized StoredPanel rename(String id, String rawName) throws PanelStoreException {
        String name = checkedName(rawName);
        StoredPanel current = read(existing(id));
        if (!current.isTrashed()) {
            requireNameFree(name, id);
        }
        StoredPanel renamed = new StoredPanel(new Panel(id, name, current.panel().content()),
                current.metadata().updatedAt(clock.instant()));
        write(renamed);
        return renamed;
    }

    /** Copies an active panel under a new name (new id, fresh timestamps). */
    public synchronized StoredPanel duplicate(String id, String rawName) throws PanelStoreException {
        String name = checkedName(rawName);
        StoredPanel source = readActive(id);
        requireNameFree(name, null);
        StoredPanel copy = new StoredPanel(new Panel(UUID.randomUUID().toString(), name, source.panel().content()),
                PanelMetadata.created(clock.instant()));
        write(copy);
        return copy;
    }

    /**
     * Replaces the content of an active panel. A panel with violations is refused
     * ({@link Kind#INVALID}); short circuits are saved and returned as a warning.
     */
    public synchronized SaveResult saveContent(String id, PanelContent content) throws PanelStoreException {
        StoredPanel current = readActive(id);
        Panel panel = new Panel(id, current.name(), content);
        refuseViolations(panel);
        StoredPanel saved = new StoredPanel(panel, current.metadata().updatedAt(clock.instant()));
        write(saved);
        return new SaveResult(saved, ShortCircuitChecker.check(content));
    }

    public synchronized void moveToTrash(String id) throws PanelStoreException {
        StoredPanel current = readActive(id);
        write(new StoredPanel(current.panel(), current.metadata().trashed(clock.instant())));
    }

    /** Restores a panel from the trash; refused while an active panel has the same name. */
    public synchronized StoredPanel restore(String id) throws PanelStoreException {
        StoredPanel current = read(existing(id));
        if (!current.isTrashed()) {
            throw PanelStoreException.of(Kind.NOT_IN_TRASH, "The panel is not in the trash.");
        }
        requireNameFree(current.name(), id);
        StoredPanel restored = new StoredPanel(current.panel(), current.metadata().restored());
        write(restored);
        return restored;
    }

    /** Deletes the file of a panel that is in the trash. */
    public synchronized void deletePermanently(String id) throws PanelStoreException {
        Path file = existing(id);
        StoredPanel current = read(file);
        if (!current.isTrashed()) {
            throw PanelStoreException.of(Kind.NOT_IN_TRASH, "The panel is not in the trash.");
        }
        try {
            Files.delete(file);
        } catch (IOException e) {
            throw PanelStoreException.io("The panel file cannot be deleted: " + file, e);
        }
    }

    // ---- helpers ----

    private String checkedName(String rawName) throws PanelStoreException {
        String name = PanelNames.normalize(rawName);
        List<Violation> violations = PanelValidator.validateName(name);
        if (!violations.isEmpty()) {
            throw PanelStoreException.invalid(violations);
        }
        return name;
    }

    private void refuseViolations(Panel panel) throws PanelStoreException {
        List<Violation> violations = PanelValidator.validate(panel);
        if (!violations.isEmpty()) {
            throw PanelStoreException.invalid(violations);
        }
    }

    /** Throws {@link Kind#NAME_CONFLICT} when an active panel other than {@code excludedId} has this name. */
    private void requireNameFree(String name, String excludedId) throws PanelStoreException {
        String key = PanelNames.uniquenessKey(name);
        for (StoredPanel other : list().active()) {
            if (!other.id().equals(excludedId) && PanelNames.uniquenessKey(other.name()).equals(key)) {
                throw PanelStoreException.of(Kind.NAME_CONFLICT, "A panel with this name already exists.");
            }
        }
    }

    private StoredPanel readActive(String id) throws PanelStoreException {
        StoredPanel current = read(existing(id));
        if (current.isTrashed()) {
            throw PanelStoreException.of(Kind.IN_TRASH, "The panel is in the trash.");
        }
        return current;
    }

    /** The file of a panel id; a value that is not a UUID can never name a file (no path tricks). */
    private Path existing(String id) throws PanelStoreException {
        if (!ID.matcher(id).matches()) {
            throw PanelStoreException.of(Kind.NOT_FOUND, "Panel not found.");
        }
        Path file = directory.resolve(id + EXTENSION);
        if (!Files.isRegularFile(file)) {
            throw PanelStoreException.of(Kind.NOT_FOUND, "Panel not found.");
        }
        return file;
    }

    private StoredPanel read(Path file) throws PanelStoreException {
        String fileName = file.getFileName().toString();
        byte[] bytes;
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                throw PanelStoreException.unreadable(UnreadableReason.TOO_LARGE,
                        "The file is larger than " + MAX_FILE_BYTES + " bytes.", null);
            }
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            throw PanelStoreException.unreadable(UnreadableReason.IO_ERROR,
                    "The file cannot be read: " + e.getMessage(), e);
        }
        StoredPanel stored;
        try {
            stored = PanelCodec.read(new String(bytes, StandardCharsets.UTF_8));
        } catch (PanelFormatException e) {
            UnreadableReason reason = switch (e.kind()) {
                case NEWER_VERSION -> UnreadableReason.NEWER_VERSION;
                case UNSUPPORTED_VERSION -> UnreadableReason.UNSUPPORTED_VERSION;
                case MALFORMED_JSON, INVALID_STRUCTURE -> UnreadableReason.INVALID_FORMAT;
            };
            throw PanelStoreException.unreadable(reason, e.getMessage(), e);
        }
        if (!fileName.equals(stored.id().toLowerCase(Locale.ROOT) + EXTENSION)) {
            throw PanelStoreException.unreadable(UnreadableReason.ID_MISMATCH,
                    "The panel id does not match the file name.", null);
        }
        return stored;
    }

    /** Writes {@code <id>.json} through a temp file in the same directory and an atomic move. */
    private void write(StoredPanel stored) throws PanelStoreException {
        Path target = directory.resolve(stored.id() + EXTENSION);
        Path temp = directory.resolve(stored.id() + EXTENSION + ".tmp");
        byte[] bytes = PanelCodec.write(stored).getBytes(StandardCharsets.UTF_8);
        try {
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                throw new IOException("The file system does not support atomic moves", e);
            }
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw PanelStoreException.io("The panel cannot be written: " + target, e);
        }
    }
}
