package app.electrical.core.storage;

import static app.electrical.core.storage.ZipSupport.entries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.BundleException.Reason;
import app.electrical.core.support.Fixtures;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Batch import of panel files and bundles, and the export-all to import-all round trip. */
class PanelImporterTest {

    private static final String SUFFIX = "(імпорт)";

    @TempDir
    Path dir;

    private PanelStore target;
    private PanelStore source;

    @AfterEach
    void close() {
        if (target != null) {
            target.close();
        }
        if (source != null) {
            source.close();
        }
    }

    private PanelStore target() throws Exception {
        target = PanelStore.open(dir.resolve("target"));
        return target;
    }

    private PanelStore source() throws Exception {
        source = PanelStore.open(dir.resolve("source"));
        return source;
    }

    private static Path fixture(String name) {
        return Fixtures.dir().resolve("panel-exchange/valid").resolve(name);
    }

    private static List<String> sources(List<ImportItem> items) {
        return items.stream().map(ImportItem::source).toList();
    }

    // ---- success ----

    @Test
    void aMixedBatchOfJsonFilesAndBundlesImportsEverythingInOrder() throws Exception {
        PanelStore src = source();
        src.create("Alpha");
        src.create("Beta");
        Path bundle = dir.resolve("all.zip");
        src.exportAllTo(bundle);
        Path single = fixture("minimal.json");

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(single, bundle), SUFFIX);

        assertThat(items).allSatisfy(i -> assertThat(i.imported()).isPresent());
        assertThat(sources(items)).containsExactlyInAnyOrder("minimal.json", "Alpha.json", "Beta.json");
        assertThat(sources(items).get(0)).isEqualTo("minimal.json");
        assertThat(target.list().active()).hasSize(3);
    }

    @Test
    void nameSuffixesCountPanelsImportedEarlierInTheSameBatch() throws Exception {
        PanelStore src = source();
        StoredPanel p = src.create("P");
        Path file = dir.resolve("p.json");
        src.exportTo(p.id(), file);
        Path bundle = dir.resolve("all.zip");
        src.exportAllTo(bundle);

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(file, bundle, file), SUFFIX);

        assertThat(items).extracting(i -> i.imported().orElseThrow().name())
                .containsExactly("P", "P " + SUFFIX, "P " + SUFFIX + " 2");
        assertThat(items).extracting(i -> i.imported().orElseThrow().id()).doesNotHaveDuplicates();
    }

    @Test
    void oneBadFileDoesNotStopTheOthers() throws Exception {
        Path bad = dir.resolve("bad.json");
        Files.writeString(bad, "{ this is not json");
        Path missing = dir.resolve("missing.json");

        List<ImportItem> items = PanelImporter.importAll(target(),
                List.of(fixture("minimal.json"), bad, missing, fixture("full.json")), SUFFIX);

        assertThat(sources(items)).containsExactly("minimal.json", "bad.json", "missing.json", "full.json");
        assertThat(items.get(0).imported()).isPresent();
        assertThat(items.get(1).failure()).containsInstanceOf(PanelStoreException.class);
        assertThat(items.get(2).failure()).containsInstanceOf(PanelStoreException.class);
        assertThat(items.get(3).imported()).isPresent();
        assertThat(target.list().active()).hasSize(2);
    }

    @Test
    void aBadEntryInsideABundleFailsAloneAndLaterEntriesAreImported() throws Exception {
        byte[] good = Files.readAllBytes(fixture("minimal.json"));
        Path archive = ZipSupport.write(dir.resolve("mixed.zip"),
                entries("bad.json", "not json at all", "dir/good.json", good, "notes.txt", "ignored"));

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(archive), SUFFIX);

        assertThat(sources(items)).containsExactly("bad.json", "good.json");
        assertThat(items.get(0).failure()).isPresent();
        assertThat(items.get(1).imported()).isPresent();
        assertThat(target.list().active()).hasSize(1);
    }

    @Test
    void anEmptyBatchGivesNoItems() throws Exception {
        assertThat(PanelImporter.importAll(target(), List.of(), SUFFIX)).isEmpty();
    }

    @Test
    void aZipIsRecognisedByAnUppercaseExtension() throws Exception {
        Path archive = ZipSupport.write(dir.resolve("ALL.ZIP"),
                entries("m.json", Files.readAllBytes(fixture("minimal.json"))));

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(archive), SUFFIX);

        assertThat(sources(items)).containsExactly("m.json");
    }

    // ---- errors ----

    private static Reason reason(ImportItem item) {
        return ((BundleException) item.failure().orElseThrow()).reason();
    }

    @Test
    void anArchiveWithoutPanelFilesIsOneEmptyArchiveFailureNamedAfterTheArchive() throws Exception {
        Path archive = ZipSupport.write(dir.resolve("none.zip"), entries("readme.txt", "x", ".h.json", "{}"));

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(archive), SUFFIX);

        assertThat(items).hasSize(1);
        assertThat(items.get(0).source()).isEqualTo("none.zip");
        assertThat(reason(items.get(0))).isEqualTo(Reason.EMPTY_ARCHIVE);
    }

    @Test
    void aViolatingArchiveImportsNothingAndOthersInTheBatchStillImport() throws Exception {
        byte[] good = Files.readAllBytes(fixture("minimal.json"));
        Map<String, byte[]> many = new LinkedHashMap<>();
        many.put("first.json", good);
        for (int i = 0; i < PanelBundle.MAX_JSON_ENTRIES; i++) {
            many.put("p" + i + ".json", good);
        }
        Path archive = ZipSupport.write(dir.resolve("many.zip"), many);

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(archive, fixture("full.json")), SUFFIX);

        assertThat(items).hasSize(2);
        assertThat(items.get(0).source()).isEqualTo("many.zip");
        assertThat(reason(items.get(0))).isEqualTo(Reason.TOO_MANY_ENTRIES);
        assertThat(items.get(1).imported()).isPresent();
        assertThat(target.list().active()).hasSize(1);
    }

    @Test
    void anOversizedEntryRefusesTheWholeArchive() throws Exception {
        byte[] huge = new byte[(int) PanelBundle.MAX_ENTRY_BYTES + 1];
        java.util.Arrays.fill(huge, (byte) ' ');
        Path archive = ZipSupport.write(dir.resolve("huge.zip"),
                entries("ok.json", Files.readAllBytes(fixture("minimal.json")), "huge.json", huge));

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(archive), SUFFIX);

        assertThat(items).hasSize(1);
        assertThat(reason(items.get(0))).isEqualTo(Reason.ENTRY_TOO_LARGE);
        assertThat(target.list().active()).isEmpty();
    }

    @Test
    void aCorruptArchiveIsAnInvalidArchiveFailure() throws Exception {
        Path archive = dir.resolve("broken.zip");
        Files.writeString(archive, "PK this is not really a zip");

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(archive), SUFFIX);

        assertThat(items).hasSize(1);
        assertThat(reason(items.get(0))).isEqualTo(Reason.INVALID_ARCHIVE);
    }

    // ---- round trip and byte path ----

    @Test
    void exportAllThenImportAllRestoresEveryActivePanelButNotTheTrashedOne() throws Exception {
        PanelStore src = source();
        StoredPanel a = src.create("Щит 1");
        StoredPanel b = src.create("Щит 2");
        StoredPanel trashed = src.create("Trashed");
        src.moveToTrash(trashed.id());
        Path bundle = dir.resolve("bundle.zip");
        src.exportAllTo(bundle);

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(bundle), SUFFIX);

        assertThat(items).hasSize(2).allSatisfy(i -> assertThat(i.imported()).isPresent());
        assertThat(target.list().active()).extracting(StoredPanel::name).containsExactlyInAnyOrder("Щит 1", "Щит 2");
        assertThat(target.load(a.id()).panel().content()).isEqualTo(a.panel().content());
        assertThat(target.load(b.id()).panel()).isEqualTo(b.panel());
        assertThat(target.list().trashed()).isEmpty();
    }

    @Test
    void importingABundleIntoItsOwnStoreRenamesAndRenumbersTheCopies() throws Exception {
        PanelStore src = source();
        src.create("A");
        Path bundle = dir.resolve("b.zip");
        src.exportAllTo(bundle);

        List<ImportItem> items = PanelImporter.importAll(src, List.of(bundle, bundle), SUFFIX);

        assertThat(items).extracting(i -> i.imported().orElseThrow().name())
                .containsExactly("A " + SUFFIX, "A " + SUFFIX + " 2");
    }

    @Test
    void importPanelFromBytesGivesTheSameResultAsFromThePath() throws Exception {
        Path file = fixture("full.json");
        try (PanelStore byPath = PanelStore.open(dir.resolve("p")); PanelStore byBytes = PanelStore.open(dir.resolve("b"))) {
            StoredPanel viaPath = byPath.importPanel(file, SUFFIX);
            StoredPanel viaBytes = byBytes.importPanel(Files.readAllBytes(file), SUFFIX);

            assertThat(viaBytes.panel()).isEqualTo(viaPath.panel());
            assertThat(byBytes.importPanel(Files.readAllBytes(file), SUFFIX).name()).isEqualTo(viaPath.name() + " " + SUFFIX);
        }
    }

    @Test
    void importPanelFromBrokenBytesFailsAsUnreadableAndCreatesNothing() throws Exception {
        PanelStore store = target();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> store.importPanel(new byte[] {1, 2, 3}, SUFFIX))
                .isInstanceOf(PanelStoreException.class);

        assertThat(store.list().active()).isEmpty();
    }

    // ---- shared sample ----

    @Test
    void theSharedSampleBundleImportsWithoutArchiveErrors() throws Exception {
        Path sample = Fixtures.dir().resolve("panel-exchange/bundle/sample.zip");
        assumeTrue(Files.exists(sample), "shared bundle/sample.zip is not there yet");

        List<ImportItem> items = PanelImporter.importAll(target(), List.of(sample), SUFFIX);

        assertThat(items).isNotEmpty();
        assertThat(items).allSatisfy(i -> assertThat(i.source()).endsWith(".json").doesNotContain("/"));
        System.out.println("sample.zip: " + items.stream()
                .map(i -> i.source() + "=" + (i.imported().isPresent() ? "ok" : "failed")).toList());
    }
}
