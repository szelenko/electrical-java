package app.electrical.core.storage;

import app.electrical.core.format.PanelCodec;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.BundleException.Reason;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The bulk exchange container: a {@code .zip} whose entries are ordinary panel files at the archive root, named
 * {@code <sanitised panel name>.json} (duplicates compared after full Unicode lower-casing get {@code " (2)"}, {@code " (3)"}, ... before
 * the extension; UTF-8 entry names). Entries are only ever read as streams, never extracted to a path.
 */
public final class PanelBundle {

    public static final long MAX_ARCHIVE_BYTES = 50L * 1024 * 1024;
    public static final int MAX_JSON_ENTRIES = 500;
    public static final long MAX_ENTRY_BYTES = 6L * 1024 * 1024;
    public static final long MAX_TOTAL_BYTES = 200L * 1024 * 1024;

    private static final String JSON = ".json";
    private static final String MAC_RESOURCE_DIRECTORY = "__MACOSX";

    private PanelBundle() {
    }

    /** The zip bytes for these panels (written as active), in the given order. */
    static byte[] write(List<StoredPanel> panels) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Set<String> used = new HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (StoredPanel panel : panels) {
                zip.putNextEntry(new ZipEntry(entryName(panel.name(), used)));
                zip.write(PanelCodec.write(panel).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static String entryName(String panelName, Set<String> used) {
        String base = FileNames.bundleEntryStem(panelName);
        String candidate = base + JSON;
        for (int n = 2; !used.add(candidate.toLowerCase(Locale.ROOT)); n++) {
            candidate = base + " (" + n + ")" + JSON;
        }
        return candidate;
    }

    /**
     * Passes every importable {@code .json} entry (any depth; no path segment other than {@code .} starting with a dot or equal to {@code __MACOSX}; STORE/DEFLATE only) to
     * {@code handler} as (base name, content). The archive limits are checked on a first full pass, so a violated
     * limit fails the whole archive before anything is handed out.
     */
    public static void forEachPanelFile(Path archive, BiConsumer<String, byte[]> handler) throws BundleException {
        if (sizeOf(archive) > MAX_ARCHIVE_BYTES) {
            throw new BundleException(Reason.ARCHIVE_TOO_LARGE, "The archive is larger than " + MAX_ARCHIVE_BYTES
                    + " bytes.", null);
        }
        walk(archive, (name, bytes) -> { });
        walk(archive, handler);
    }

    private static long sizeOf(Path archive) throws BundleException {
        try {
            return Files.size(archive);
        } catch (IOException e) {
            throw new BundleException(Reason.INVALID_ARCHIVE, "The archive cannot be read.", e);
        }
    }

    private static void walk(Path archive, BiConsumer<String, byte[]> handler) throws BundleException {
        long total = 0;
        int jsonEntries = 0;
        byte[] buffer = new byte[64 * 1024];
        try (InputStream file = Files.newInputStream(archive, LinkOption.NOFOLLOW_LINKS);
             ZipInputStream zip = new ZipInputStream(file, StandardCharsets.UTF_8)) {
            requireZipSignature(archive);
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String baseName = importableName(entry);
                if (baseName == null) {
                    // skipped entries are still inflated and their bytes count towards the total limit
                    for (int n = zip.read(buffer); n >= 0; n = zip.read(buffer)) {
                        total += n;
                        requireTotal(total);
                    }
                    continue;
                }
                if (++jsonEntries > MAX_JSON_ENTRIES) {
                    throw new BundleException(Reason.TOO_MANY_ENTRIES, "More than " + MAX_JSON_ENTRIES
                            + " panel files.", null);
                }
                byte[] bytes = zip.readNBytes((int) MAX_ENTRY_BYTES + 1);
                if (bytes.length > MAX_ENTRY_BYTES) {
                    throw new BundleException(Reason.ENTRY_TOO_LARGE, "An entry is larger than " + MAX_ENTRY_BYTES
                            + " bytes.", null);
                }
                total += bytes.length;
                requireTotal(total);
                handled(handler, baseName, bytes);
            }
        } catch (IOException | RuntimeException e) {
            throw new BundleException(Reason.INVALID_ARCHIVE, "The archive cannot be read.", e);
        }
    }

    /** Local file header ({@code PK 03 04}) or empty archive ({@code PK 05 06}); anything else is not a zip. */
    private static void requireZipSignature(Path archive) throws IOException, BundleException {
        byte[] head;
        try (InputStream in = Files.newInputStream(archive, LinkOption.NOFOLLOW_LINKS)) {
            head = in.readNBytes(4);
        }
        boolean zip = head.length == 4 && head[0] == 'P' && head[1] == 'K'
                && ((head[2] == 3 && head[3] == 4) || (head[2] == 5 && head[3] == 6));
        if (!zip) {
            throw new BundleException(Reason.INVALID_ARCHIVE, "The file is not a ZIP archive.", null);
        }
    }

    /** A handler failure is never an archive problem: {@link PanelImporter} turns it into that entry's failed item. */
    private static void handled(BiConsumer<String, byte[]> handler, String baseName, byte[] bytes) {
        try {
            handler.accept(baseName, bytes);
        } catch (RuntimeException e) {
            // the remaining entries are still processed
        }
    }

    private static void requireTotal(long total) throws BundleException {
        if (total > MAX_TOTAL_BYTES) {
            throw new BundleException(Reason.TOTAL_TOO_LARGE, "The archive holds more than " + MAX_TOTAL_BYTES
                    + " bytes of data.", null);
        }
    }

    /** The base name of an importable entry, or null when the entry is skipped. */
    private static String importableName(ZipEntry entry) {
        if (entry.isDirectory() || (entry.getMethod() != ZipEntry.STORED && entry.getMethod() != ZipEntry.DEFLATED)) {
            return null;
        }
        String[] parts = entry.getName().replace('\\', '/').split("/");
        if (parts.length == 0) {
            return null;
        }
        for (String part : parts) {
            if (!part.equals(".") && (part.startsWith(".") || part.equals(MAC_RESOURCE_DIRECTORY))) {
                return null;
            }
        }
        String base = parts[parts.length - 1];
        return !base.isEmpty() && base.toLowerCase(Locale.ROOT).endsWith(JSON) ? base : null;
    }
}
