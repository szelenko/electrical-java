package app.electrical.core.storage;

import static app.electrical.core.storage.ZipSupport.bytes;
import static app.electrical.core.storage.ZipSupport.entries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.core.storage.BundleException.Reason;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The bundle container: writing, the import entry filter and every archive limit. */
class PanelBundleTest {

    @TempDir
    Path dir;

    private record Seen(String name, byte[] bytes) {
    }

    private List<Seen> read(Path archive) throws BundleException {
        List<Seen> seen = new ArrayList<>();
        PanelBundle.forEachPanelFile(archive, (name, content) -> seen.add(new Seen(name, content)));
        return seen;
    }

    private List<String> names(Path archive) throws BundleException {
        return read(archive).stream().map(Seen::name).toList();
    }

    private Path zip(Map<String, byte[]> entries) throws IOException {
        return ZipSupport.write(dir.resolve("a-" + System.nanoTime() + ".zip"), entries);
    }

    // ---- write ----

    @Test
    void writtenEntriesAreAtTheRootUtf8NamedAndEqualToTheSingleExportBytes() throws Exception {
        try (PanelStore store = PanelStore.open(dir.resolve("data"))) {
            var a = store.create("Щит 1");
            var b = store.create("a/b");
            Path single = dir.resolve("single.json");
            store.exportTo(a.id(), single);
            Path all = dir.resolve("all.zip");

            assertThat(store.exportAllTo(all)).isEqualTo(2);

            var entries = ZipSupport.read(Files.readAllBytes(all));
            assertThat(entries.keySet()).containsExactlyInAnyOrder("Щит 1.json", "a_b.json");
            assertThat(entries.keySet()).noneMatch(n -> n.contains("/"));
            assertThat(entries.get("Щит 1.json")).isEqualTo(Files.readAllBytes(single));
            Path singleB = dir.resolve("b.json");
            store.exportTo(b.id(), singleB);
            assertThat(entries.get("a_b.json")).isEqualTo(Files.readAllBytes(singleB));
        }
    }

    @Test
    void trashedPanelsAreNotWritten() throws Exception {
        try (PanelStore store = PanelStore.open(dir.resolve("data"))) {
            store.create("Active");
            var gone = store.create("Gone");
            store.moveToTrash(gone.id());
            Path all = dir.resolve("all.zip");

            assertThat(store.exportAllTo(all)).isEqualTo(1);

            assertThat(ZipSupport.read(Files.readAllBytes(all)).keySet()).containsExactly("Active.json");
        }
    }

    @Test
    void exportingWithoutActivePanelsWritesAnEmptyArchiveAndReportsZero() throws Exception {
        try (PanelStore store = PanelStore.open(dir.resolve("data"))) {
            Path all = dir.resolve("all.zip");

            assertThat(store.exportAllTo(all)).isZero();

            assertThat(ZipSupport.read(Files.readAllBytes(all))).isEmpty();
        }
    }

    // ---- entry filter ----

    @Test
    void jsonEntriesAtAnyDepthAreAcceptedWithTheirBaseName() throws Exception {
        Path archive = zip(entries("a.json", "1", "dir/b.json", "2", "x/y/z/c.json", "3"));

        assertThat(names(archive)).containsExactly("a.json", "b.json", "c.json");
    }

    @Test
    void aDotSegmentIsNotAHiddenPath() throws Exception {
        assertThat(names(zip(entries("./a.json", "1", "./d/./b.json", "2")))).containsExactly("a.json", "b.json");
    }

    @Test
    void uppercaseJsonExtensionIsAccepted() throws Exception {
        assertThat(names(zip(entries("A.JSON", "1", "b.Json", "2")))).containsExactly("A.JSON", "b.Json");
    }

    @Test
    void entriesInHiddenFoldersAndHiddenFilesAreSkipped() throws Exception {
        Path archive = zip(entries(
                ".x/a.json", "1",
                "a/.hidden/b.json", "2",
                ".dotfile.json", "3",
                "d/.dotfile.json", "4",
                "a/__MACOSX/b.json", "5",
                "__MACOSX/x.json", "6",
                "__MACOSX/._x.json", "7",
                "ok.json", "8"));

        assertThat(names(archive)).containsExactly("ok.json");
    }

    @Test
    void nonJsonAndDirectoryEntriesAreSkipped() throws Exception {
        Path archive = zip(entries("readme.txt", "x", "dir/", "", "a.json.bak", "x", "notes.zip", "x",
                "json", "x", "p.json", "1"));

        assertThat(names(archive)).containsExactly("p.json");
    }

    @Test
    void anArchiveWithOnlySkippedEntriesDeliversNothing() throws Exception {
        assertThat(names(zip(entries("a.txt", "x", ".b.json", "x")))).isEmpty();
    }

    @Test
    void entryContentIsDeliveredByteForByte() throws Exception {
        byte[] content = {0, 1, 2, (byte) 0xff, 10};

        List<Seen> seen = read(zip(entries("a.json", content)));

        assertThat(seen.get(0).bytes()).isEqualTo(content);
    }

    @Test
    void entryNamesDoNotInfluenceWhereAnythingIsWritten() throws Exception {
        // a ".." segment starts with a dot, so that entry is skipped; an absolute name keeps only its base name
        Path archive = zip(entries("../../evil.json", "{}", "/abs/evil2.json", "{}"));
        long before = Files.list(dir).count();

        assertThat(names(archive)).containsExactly("evil2.json");

        assertThat(Files.list(dir).count()).isEqualTo(before);
        assertThat(dir.getParent().resolve("evil.json")).doesNotExist();
    }

    @Test
    void aHandlerFailureDoesNotStopTheLaterEntries() throws Exception {
        Path archive = zip(entries("a.json", "1", "b.json", "2", "c.json", "3"));
        List<String> handled = new ArrayList<>();

        PanelBundle.forEachPanelFile(archive, (name, content) -> {
            handled.add(name);
            if (name.equals("a.json")) {
                throw new IllegalStateException("boom");
            }
        });

        assertThat(handled).containsExactly("a.json", "b.json", "c.json");
    }

    // ---- limits ----

    private void assertRefusedBeforeAnyEntry(Path archive, Reason reason) {
        List<String> handled = new ArrayList<>();
        assertThatThrownBy(() -> PanelBundle.forEachPanelFile(archive, (n, b) -> handled.add(n)))
                .isInstanceOfSatisfying(BundleException.class, e -> assertThat(e.reason()).isEqualTo(reason));
        assertThat(handled).as("a violating archive hands out nothing").isEmpty();
    }

    @Test
    void anArchiveFileOverFiftyMiBIsRefusedWithoutReadingIt() throws Exception {
        Path big = dir.resolve("big.zip");
        try (RandomAccessFile file = new RandomAccessFile(big.toFile(), "rw")) {
            file.setLength(PanelBundle.MAX_ARCHIVE_BYTES + 1);
        }

        assertRefusedBeforeAnyEntry(big, Reason.ARCHIVE_TOO_LARGE);
    }

    @Test
    void anArchiveFileOfExactlyFiftyMiBPassesTheSizeCheck() throws Exception {
        Path big = dir.resolve("exact.zip");
        try (RandomAccessFile file = new RandomAccessFile(big.toFile(), "rw")) {
            file.setLength(PanelBundle.MAX_ARCHIVE_BYTES);
        }

        // zeros are not a zip: whatever happens, it is not the size limit
        try {
            PanelBundle.forEachPanelFile(big, (n, b) -> { });
        } catch (BundleException e) {
            assertThat(e.reason()).isNotEqualTo(Reason.ARCHIVE_TOO_LARGE);
        }
    }

    @Test
    void fiveHundredJsonEntriesAreAcceptedAndFiveHundredAndOneRefused() throws Exception {
        Map<String, byte[]> ok = new LinkedHashMap<>();
        for (int i = 0; i < PanelBundle.MAX_JSON_ENTRIES; i++) {
            ok.put("p" + i + ".json", bytes("{}"));
        }
        assertThat(read(zip(ok))).hasSize(500);

        Map<String, byte[]> tooMany = new LinkedHashMap<>(ok);
        tooMany.put("one-more.json", bytes("{}"));
        assertRefusedBeforeAnyEntry(zip(tooMany), Reason.TOO_MANY_ENTRIES);
    }

    @Test
    void skippedEntriesDoNotCountTowardsTheEntryLimit() throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 0; i < 600; i++) {
            entries.put("skip" + i + ".txt", bytes("x"));
        }
        entries.put("a.json", bytes("{}"));

        assertThat(names(zip(entries))).containsExactly("a.json");
    }

    @Test
    void anEntryOverSixMiBUncompressedIsRefusedEvenWhenTheArchiveIsTiny() throws Exception {
        byte[] huge = new byte[(int) PanelBundle.MAX_ENTRY_BYTES + 1];
        java.util.Arrays.fill(huge, (byte) 'a');
        Path archive = zip(entries("ok.json", "{}", "huge.json", huge));

        assertThat(Files.size(archive)).isLessThan(100_000);
        assertRefusedBeforeAnyEntry(archive, Reason.ENTRY_TOO_LARGE);
    }

    @Test
    void anEntryOfExactlySixMiBIsAccepted() throws Exception {
        byte[] exact = new byte[(int) PanelBundle.MAX_ENTRY_BYTES];
        java.util.Arrays.fill(exact, (byte) 'a');

        List<Seen> seen = read(zip(entries("exact.json", exact)));

        assertThat(seen).hasSize(1);
        assertThat(seen.get(0).bytes()).hasSize((int) PanelBundle.MAX_ENTRY_BYTES);
    }

    private Path archiveOfSixMiBEntries(int count) throws IOException {
        Path file = dir.resolve("total-" + count + ".zip");
        byte[] chunk = new byte[1024 * 1024];
        java.util.Arrays.fill(chunk, (byte) 'a');
        try (OutputStream out = Files.newOutputStream(file);
             ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (int i = 0; i < count; i++) {
                zip.putNextEntry(new ZipEntry("p" + i + ".json"));
                for (int m = 0; m < 6; m++) {
                    zip.write(chunk);
                }
                zip.closeEntry();
            }
        }
        return file;
    }

    @Test
    void moreThanTwoHundredMiBInTotalIsRefusedAndNothingIsHandedOut() throws Exception {
        // 35 x 6 MiB = 210 MiB of highly compressible data in a tiny archive
        Path archive = archiveOfSixMiBEntries(35);

        assertThat(Files.size(archive)).isLessThan(PanelBundle.MAX_ARCHIVE_BYTES);
        assertRefusedBeforeAnyEntry(archive, Reason.TOTAL_TOO_LARGE);
    }

    @Test
    void justUnderTwoHundredMiBInTotalIsAccepted() throws Exception {
        // 33 x 6 MiB = 198 MiB
        assertThat(read(archiveOfSixMiBEntries(33))).hasSize(33);
    }

    // ---- corrupt ----

    @Test
    void textThatIsNotAZipIsAnInvalidArchive() throws Exception {
        Path file = dir.resolve("x.zip");
        Files.writeString(file, "this is definitely not a zip archive, just text");

        assertRefusedBeforeAnyEntry(file, Reason.INVALID_ARCHIVE);
    }

    @Test
    void aTruncatedArchiveIsAnInvalidArchive() throws Exception {
        byte[] noise = new byte[8000];
        new java.util.Random(42).nextBytes(noise);
        byte[] whole = Files.readAllBytes(zip(entries("a.json", noise)));
        Path cut = dir.resolve("cut.zip");
        Files.write(cut, java.util.Arrays.copyOf(whole, 4000));

        assertRefusedBeforeAnyEntry(cut, Reason.INVALID_ARCHIVE);
    }

    @Test
    void aMissingArchiveFileIsAnInvalidArchive() {
        assertRefusedBeforeAnyEntry(dir.resolve("missing.zip"), Reason.INVALID_ARCHIVE);
    }
}
