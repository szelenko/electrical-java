package app.electrical.core.storage;

import app.electrical.core.format.PanelCodec;
import app.electrical.core.format.PanelFormatException;
import app.electrical.core.model.Limits;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.storage.PanelStoreException.Kind;
import app.electrical.core.storage.PanelStoreException.Operation;
import app.electrical.core.validation.PanelNames;
import app.electrical.core.validation.PanelValidator;
import app.electrical.core.validation.Violation;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Local panel storage: one {@code <id>.json} file per panel in one directory (panel id = file name; the name is
 * a unique attribute, never a file name; trash state lives in the file's metadata). Writes go through a temp
 * file in the same directory and an atomic move (a plain replacing move where the file system has none), so a crash
 * does not leave a half-written panel.
 *
 * <p>Rules (mirror of the online backend, for one user): the name is normalised (trimmed, NFC) and must be
 * unique among panels that are not in the trash, case-insensitively; a panel in the trash may be renamed and
 * keeps its name, but cannot be restored while another active panel has that name. Saving refuses a panel
 * with violations and returns short circuits as a warning. Unreadable files never fail a listing: they come
 * back as {@link BrokenPanel}s.
 *
 * <p>One running instance per directory: {@link #open} takes an exclusive lock on {@code .lock} and fails with
 * {@link Kind#ALREADY_RUNNING} while another process (or store) holds it; {@link #close()} releases it. Stale
 * {@code *.json.tmp} files left by a crash are removed on open (only while holding the lock). The methods are
 * synchronised within the process. Call them off the UI thread.
 *
 * <p>The name-uniqueness check only sees readable panels: files that cannot be loaded (including panels
 * created by a newer version, {@link UnreadableReason#NEWER_VERSION}) are ignored by it (accepted limitation),
 * so such a file may hold a name that a new panel then also takes. Symbolic links are never followed, listed
 * or written over.
 */
public final class PanelStore implements AutoCloseable {

    /** Larger files are listed as {@link UnreadableReason#TOO_LARGE} instead of being read. */
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    private static final String EXTENSION = ".json";
    private static final String LOCK_FILE = ".lock";
    private static final String TEMP_SUFFIX = ".json.tmp";

    private final Path directory;
    private final Clock clock;
    private final FileChannel lockChannel;
    private final FileLock lock;

    private PanelStore(Path directory, Clock clock, FileChannel lockChannel, FileLock lock) {
        this.directory = directory;
        this.clock = clock;
        this.lockChannel = lockChannel;
        this.lock = lock;
    }

    /** Opens (and creates, if missing) the storage in {@code directory}. */
    public static PanelStore open(Path directory) throws PanelStoreException {
        return open(directory, Clock.systemUTC());
    }

    /** Fails with {@link Kind#ALREADY_RUNNING} when another instance holds the directory. */
    public static PanelStore open(Path directory, Clock clock) throws PanelStoreException {
        FileChannel channel = null;
        try {
            Files.createDirectories(directory);
            channel = FileChannel.open(directory.resolve(LOCK_FILE), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE);
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException e) {
                lock = null;
            }
            if (lock == null) {
                channel.close();
                throw PanelStoreException.of(Kind.ALREADY_RUNNING, "The storage is used by another instance.");
            }
            removeStaleTempFiles(directory);
            return new PanelStore(directory, clock, channel, lock);
        } catch (IOException e) {
            if (channel != null) {
                try {
                    channel.close();
                } catch (IOException suppressed) {
                    e.addSuppressed(suppressed);
                }
            }
            throw PanelStoreException.io(Operation.OPEN, PanelStoreException.detail(directory, e), e);
        }
    }

    private static void removeStaleTempFiles(Path directory) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*" + TEMP_SUFFIX)) {
            for (Path file : stream) {
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }

    /** Releases the directory lock; the store must not be used afterwards. Safe to call twice. */
    @Override
    public synchronized void close() {
        try {
            lock.release();
        } catch (IOException ignored) {
            // closing the channel below releases the lock anyway
        }
        try {
            lockChannel.close();
        } catch (IOException ignored) {
            // nothing left to do on shutdown
        }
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
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    files.add(file);
                }
            }
        } catch (IOException e) {
            throw PanelStoreException.io(Operation.LIST, PanelStoreException.detail(directory, e), e);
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

    /**
     * Creates a panel with the given content (a "save as" copy): a new id, fresh timestamps. A content with
     * violations is refused ({@link Kind#INVALID}), like a save; short circuits are saved and returned as a warning.
     */
    public synchronized SaveResult createFrom(String rawName, PanelContent content) throws PanelStoreException {
        String name = checkedName(rawName);
        requireNameFree(name, null);
        StoredPanel stored = new StoredPanel(new Panel(UUID.randomUUID().toString(), name, content),
                PanelMetadata.created(clock.instant()));
        refuseViolations(stored.panel());
        write(stored);
        return new SaveResult(stored, ShortCircuitChecker.check(content));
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
            throw PanelStoreException.io(Operation.DELETE, PanelStoreException.detail(file, e), e);
        }
        syncDirectory();
    }

    /**
     * Deletes the files of all readable panels in the trash, one by one. Every panel is tried: after a failure the
     * others are still deleted, then the first failure is thrown (the later ones are added as suppressed). Files that
     * cannot be read are listed as broken, not as trashed, so they are neither deleted nor counted. Returns the
     * number of panels deleted.
     */
    public synchronized int emptyTrash() throws PanelStoreException {
        int deleted = 0;
        PanelStoreException first = null;
        for (StoredPanel panel : list().trashed()) {
            try {
                deletePermanently(panel.id());
                deleted++;
            } catch (PanelStoreException e) {
                if (first == null) {
                    first = e;
                } else {
                    first.addSuppressed(e);
                }
            }
        }
        if (first != null) {
            throw first;
        }
        return deleted;
    }

    // ---- file exchange ----

    /**
     * Writes the panel (active or trashed; exported as an active one) to {@code target} in the panel file
     * format, replacing an existing file (atomically where the file system allows it).
     */
    public synchronized void exportTo(String id, Path target) throws PanelStoreException {
        StoredPanel current = read(existing(id));
        StoredPanel exported = new StoredPanel(current.panel(), current.metadata().restored());
        writeAtomically(target, "export.", PanelCodec.write(exported).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Imports a panel file as a new active panel. The id is kept unless a file with it exists (or it is not a
     * UUID); a name that an active panel already has gets a space and {@code conflictSuffix} (then
     * {@code conflictSuffix 2}, ...) appended. The name must be valid; the content may have violations (they show in the editor, saving
     * is refused until fixed). An unreadable file fails with {@link Kind#UNREADABLE}.
     */
    public synchronized StoredPanel importPanel(Path source, String conflictSuffix) throws PanelStoreException {
        return importLoaded(decode(source), conflictSuffix);
    }

    /** Like {@link #importPanel(Path, String)} for a panel file already read into memory (e.g. a zip entry). */
    public synchronized StoredPanel importPanel(byte[] fileBytes, String conflictSuffix) throws PanelStoreException {
        return importLoaded(parse(fileBytes), conflictSuffix);
    }

    /**
     * Writes all active panels (the trash is excluded) as a bundle, see {@link PanelBundle}, to {@code target},
     * replacing an existing file atomically. Returns the number of panels written.
     */
    public synchronized int exportAllTo(Path target) throws PanelStoreException {
        List<StoredPanel> active = list().active().stream()
                .map(p -> new StoredPanel(p.panel(), p.metadata().restored())).toList();
        byte[] zip;
        try {
            zip = PanelBundle.write(active);
        } catch (IOException e) {
            throw PanelStoreException.io(Operation.WRITE, PanelStoreException.detail(target, e), e);
        }
        writeAtomically(target, "export.", zip);
        return active.size();
    }

    private StoredPanel importLoaded(StoredPanel loaded, String conflictSuffix) throws PanelStoreException {
        String name = PanelNames.normalize(loaded.name());
        List<Violation> nameViolations = PanelValidator.validateName(name);
        if (!nameViolations.isEmpty()) {
            throw PanelStoreException.invalid(nameViolations);
        }
        List<Violation> duplicates = PanelValidator.validate(loaded.panel()).stream()
                .filter(v -> v.code().equals("id.duplicate")).toList();
        if (!duplicates.isEmpty()) {
            throw PanelStoreException.invalid(duplicates);
        }
        String id = loaded.id();
        if (!PanelValidator.UUID_PATTERN.matcher(id).matches() || Files.exists(directory.resolve(id + EXTENSION))) {
            id = UUID.randomUUID().toString();
        }
        List<String> taken = list().active().stream().map(p -> PanelNames.uniquenessKey(p.name())).toList();
        String unique = name;
        for (int attempt = 1; taken.contains(PanelNames.uniquenessKey(unique)); attempt++) {
            String suffix = " " + (attempt == 1 ? conflictSuffix : conflictSuffix + " " + attempt);
            // trailing whitespace of the cut name is dropped before the suffix, like the web backend does
            unique = TRAILING_SPACE.matcher(truncate(name, Limits.MAX_PANEL_NAME_LENGTH - suffix.codePointCount(0, suffix.length())))
                    .replaceFirst("") + suffix;
        }
        StoredPanel imported = new StoredPanel(new Panel(id, unique, loaded.panel().content()),
                PanelMetadata.created(clock.instant()));
        write(imported);
        return imported;
    }

    private static final java.util.regex.Pattern TRAILING_SPACE = java.util.regex.Pattern.compile("[\\p{Z}\\s]+$");

    private static String truncate(String text, int maxCodePoints) {
        int length = text.codePointCount(0, text.length());
        return length <= maxCodePoints ? text : text.substring(0, text.offsetByCodePoints(0, Math.max(0, maxCodePoints)));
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
        if (!PanelValidator.UUID_PATTERN.matcher(id).matches()) {
            throw PanelStoreException.of(Kind.NOT_FOUND, "Panel not found.");
        }
        Path file = directory.resolve(id + EXTENSION);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw PanelStoreException.of(Kind.NOT_FOUND, "Panel not found.");
        }
        return file;
    }

    private StoredPanel read(Path file) throws PanelStoreException {
        String fileName = file.getFileName().toString();
        StoredPanel stored = decode(file);
        if (!PanelValidator.UUID_PATTERN.matcher(stored.id()).matches()
                || !fileName.equals(stored.id() + EXTENSION)) {
            throw PanelStoreException.unreadable(UnreadableReason.ID_MISMATCH,
                    "The panel id does not match the file name.", null);
        }
        return stored;
    }

    /** Reads and parses a panel file of any name (bounded, UTF-8, format checks); the id is not checked. */
    private static StoredPanel decode(Path file) throws PanelStoreException {
        byte[] bytes;
        // a bounded read: never more than the limit + 1 bytes, whatever the file does between a size check and the read
        try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            bytes = in.readNBytes((int) MAX_FILE_BYTES + 1);
        } catch (IOException e) {
            throw PanelStoreException.unreadable(UnreadableReason.IO_ERROR,
                    "The file cannot be read: " + PanelStoreException.detail(file, e), e);
        }
        if (bytes.length > MAX_FILE_BYTES) {
            throw PanelStoreException.unreadable(UnreadableReason.TOO_LARGE,
                    "The file is larger than " + MAX_FILE_BYTES + " bytes.", null);
        }
        return parse(bytes);
    }

    private static StoredPanel parse(byte[] bytes) throws PanelStoreException {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw PanelStoreException.unreadable(UnreadableReason.INVALID_FORMAT, "The file is not valid UTF-8.", e);
        }
        StoredPanel stored;
        try {
            stored = PanelCodec.read(text);
        } catch (PanelFormatException e) {
            UnreadableReason reason = switch (e.kind()) {
                case NEWER_VERSION -> UnreadableReason.NEWER_VERSION;
                case UNSUPPORTED_VERSION -> UnreadableReason.UNSUPPORTED_VERSION;
                case MALFORMED_JSON, INVALID_STRUCTURE -> UnreadableReason.INVALID_FORMAT;
            };
            throw PanelStoreException.unreadable(reason, e.getMessage(), e);
        }
        return stored;
    }

    /** Writes {@code <id>.json} through a unique temp file in the same directory and an atomic move. */
    private void write(StoredPanel stored) throws PanelStoreException {
        Path target = directory.resolve(stored.id() + EXTENSION);
        if (Files.isSymbolicLink(target)) {
            throw PanelStoreException.io(Operation.WRITE, target + " (symbolic link)", null);
        }
        writeAtomically(target, stored.id() + ".", PanelCodec.write(stored).getBytes(StandardCharsets.UTF_8));
        syncDirectory();
    }

    /** Writes through a unique temp file next to {@code target} and an atomic move. */
    private static void writeAtomically(Path target, String tempPrefix, byte[] bytes) throws PanelStoreException {
        try {
            AtomicFiles.write(target, tempPrefix, TEMP_SUFFIX, bytes);
        } catch (IOException e) {
            throw PanelStoreException.io(Operation.WRITE, PanelStoreException.detail(target, e), e);
        }
    }

    /** Makes a rename or delete durable (fsync of the directory); not supported everywhere (Windows), so best effort. */
    private void syncDirectory() {
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException ignored) {
            // e.g. Windows cannot open a directory; the data is in the file system cache at least
        }
    }
}
