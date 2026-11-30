package app.electrical.core.storage;

import static app.electrical.core.support.Panels.base;
import static app.electrical.core.support.Panels.id;
import static app.electrical.core.support.Panels.inputCable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import app.electrical.core.format.PanelCodec;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.storage.PanelStoreException.Kind;
import app.electrical.core.support.Panels;
import app.electrical.core.validation.Violation;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Phase-8 gaps of the store: ties, restart, the instance lock, stale files, big files, versions, import/export. */
class PanelStoreLifecycleTest {

    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-11-29T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @TempDir
    Path dir;

    private final TestClock clock = new TestClock();
    private final List<PanelStore> opened = new ArrayList<>();

    @AfterEach
    void closeAll() {
        opened.forEach(PanelStore::close);
    }

    private PanelStore open(Path where) throws PanelStoreException {
        PanelStore store = PanelStore.open(where, clock);
        opened.add(store);
        return store;
    }

    private PanelStore open() throws PanelStoreException {
        return open(dir.resolve("data"));
    }

    private static PanelStoreException failure(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        return catchThrowableOfType(PanelStoreException.class, call);
    }

    private static void seed(Path directory, StoredPanel panel) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(panel.id() + ".json"), PanelCodec.write(panel), StandardCharsets.UTF_8);
    }

    private StoredPanel stored(String uuid, String name, PanelContent content) {
        return new StoredPanel(new Panel(uuid, name, content), PanelMetadata.created(clock.instant()));
    }

    private static String uuid(int n) {
        return String.format("aaaaaaaa-aaaa-4aaa-8aaa-%012d", n);
    }

    // ---- ordering with equal timestamps ----

    @Test
    void activePanelsWithEqualUpdatedAtAreOrderedByIdDescending() throws Exception {
        Path data = dir.resolve("data");
        for (int n : new int[] {2, 5, 1, 4, 3}) {
            seed(data, stored(uuid(n), "P" + n, base()));
        }

        PanelListing listing = open(data).list();

        assertThat(listing.active()).extracting(StoredPanel::id)
                .containsExactly(uuid(5), uuid(4), uuid(3), uuid(2), uuid(1));
    }

    @Test
    void theOrderOfTiesDoesNotDependOnTheDirectoryOrder() throws Exception {
        PanelStore store = open();
        List<StoredPanel> created = new ArrayList<>();
        for (String name : List.of("c", "a", "b", "e", "d")) {
            created.add(store.create(name)); // the clock is never advanced: all timestamps are equal
        }

        List<String> expected = created.stream().map(StoredPanel::id).sorted(Comparator.reverseOrder()).toList();

        assertThat(store.list().active()).extracting(StoredPanel::id).containsExactlyElementsOf(expected);
        assertThat(store.list().active()).extracting(StoredPanel::id).isEqualTo(
                store.list().active().stream().map(StoredPanel::id).toList());
    }

    @Test
    void trashedPanelsWithEqualTrashedAtAreOrderedByIdDescending() throws Exception {
        PanelStore store = open();
        List<String> ids = new ArrayList<>();
        for (String name : List.of("a", "b", "c")) {
            ids.add(store.create(name).id());
        }
        ids.forEach(i -> {
            try {
                store.moveToTrash(i);
            } catch (PanelStoreException e) {
                throw new IllegalStateException(e);
            }
        });

        assertThat(store.list().trashed()).extracting(StoredPanel::id)
                .containsExactlyElementsOf(ids.stream().sorted(Comparator.reverseOrder()).toList());
    }

    @Test
    void aStrictlyNewerTimestampAlwaysWinsOverTheIdTieBreak() throws Exception {
        Path data = dir.resolve("data");
        seed(data, stored(uuid(9), "old", base()));
        clock.advance(Duration.ofSeconds(1));
        seed(data, stored(uuid(1), "new", base()));

        assertThat(open(data).list().active()).extracting(StoredPanel::id).containsExactly(uuid(1), uuid(9));
    }

    // ---- restart ----

    @Test
    void aReopenedStoreSeesTheSameData() throws Exception {
        Path data = dir.resolve("data");
        PanelStore first = open(data);
        StoredPanel a = first.create("A");
        clock.advance(Duration.ofMinutes(1));
        StoredPanel b = first.create("B");
        first.moveToTrash(a.id());
        PanelListing before = first.list();
        first.close();

        PanelStore second = open(data);

        assertThat(second.list()).isEqualTo(before);
        assertThat(second.load(a.id()).isTrashed()).isTrue();
        assertThat(second.load(b.id()).name()).isEqualTo("B");
        assertThat(second.list().trashed()).extracting(StoredPanel::id).containsExactly(a.id());
    }

    @Test
    void changesMadeAfterAReopenAreKeptByTheNextOne() throws Exception {
        Path data = dir.resolve("data");
        PanelStore first = open(data);
        StoredPanel a = first.create("A");
        first.close();
        PanelStore second = open(data);
        second.rename(a.id(), "Renamed");
        second.close();

        assertThat(open(data).load(a.id()).name()).isEqualTo("Renamed");
    }

    @Test
    void openingAnExistingEmptyDirectoryOrANewNestedOneWorks() throws Exception {
        Path nested = dir.resolve("a").resolve("b").resolve("c");

        PanelStore store = open(nested);

        assertThat(nested).isDirectory();
        assertThat(store.list().active()).isEmpty();
    }

    @Test
    void openingWhereAFileIsFailsWithAnIoErrorOnOpen() throws Exception {
        Path file = dir.resolve("not-a-directory");
        Files.writeString(file, "x");

        PanelStoreException e = failure(() -> PanelStore.open(file, clock));

        assertThat(e.kind()).isEqualTo(Kind.IO);
        assertThat(e.operation()).contains(PanelStoreException.Operation.OPEN);
        assertThat(e.detail()).contains(file.toString());
        assertThat(file).hasContent("x");
    }

    // ---- single-instance lock ----

    @Test
    void aSecondOpenOfTheSameDirectoryIsRefused() throws Exception {
        Path data = dir.resolve("data");
        PanelStore first = open(data);
        StoredPanel a = first.create("A");

        PanelStoreException e = failure(() -> PanelStore.open(data, clock));

        assertThat(e.kind()).isEqualTo(Kind.ALREADY_RUNNING);
        assertThat(first.load(a.id()).name()).isEqualTo("A");
        assertThat(first.create("B").name()).isEqualTo("B");
    }

    @Test
    void aRefusedOpenDoesNotReleaseTheFirstInstancesLock() throws Exception {
        Path data = dir.resolve("data");
        open(data);

        assertThat(failure(() -> PanelStore.open(data, clock)).kind()).isEqualTo(Kind.ALREADY_RUNNING);
        assertThat(failure(() -> PanelStore.open(data, clock)).kind()).isEqualTo(Kind.ALREADY_RUNNING);
    }

    @Test
    void closeReleasesTheLockSoTheDirectoryCanBeOpenedAgain() throws Exception {
        Path data = dir.resolve("data");
        PanelStore first = open(data);
        first.close();

        PanelStore second = open(data);

        assertThat(second.list().active()).isEmpty();
    }

    @Test
    void closingTwiceIsHarmlessAndDoesNotStealTheNextInstancesLock() throws Exception {
        Path data = dir.resolve("data");
        PanelStore first = open(data);
        first.close();
        PanelStore second = open(data);

        first.close();

        assertThat(failure(() -> PanelStore.open(data, clock)).kind()).isEqualTo(Kind.ALREADY_RUNNING);
        assertThat(second.list().active()).isEmpty();
    }

    @Test
    void differentDirectoriesDoNotBlockEachOther() throws Exception {
        PanelStore a = open(dir.resolve("one"));
        PanelStore b = open(dir.resolve("two"));
        a.create("X");

        assertThat(b.list().active()).isEmpty();
    }

    @Test
    void aStaleLockFileWithoutAHolderDoesNotBlockOpening() throws Exception {
        Path data = Files.createDirectories(dir.resolve("data"));
        Files.writeString(data.resolve(".lock"), "left over by a crashed instance");

        PanelStore store = open(data);

        assertThat(store.create("A").name()).isEqualTo("A");
    }

    @Test
    void theLockFileIsNotListedAsAPanel() throws Exception {
        PanelStore store = open();
        store.create("A");

        assertThat(dir.resolve("data").resolve(".lock")).exists();
        assertThat(store.list().broken()).isEmpty();
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    @Timeout(30)
    void anotherProcessHoldingTheDirectoryRefusesUsAndItsCrashReleasesTheLock() throws Exception {
        Path data = dir.resolve("data");
        Process holder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"),
                LockHolderMain.class.getName(), data.toString())
                .redirectErrorStream(true).start();
        // everything the helper prints is kept (shown when the test fails); the first line is the "locked" signal
        StringBuffer output = new StringBuffer();
        CompletableFuture<String> first = new CompletableFuture<>();
        Thread drain = new Thread(() -> {
            try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(holder.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                    first.complete(line);
                }
            } catch (IOException e) {
                output.append("[reading failed: ").append(e).append("]\n");
            } finally {
                first.complete("<helper ended without output>");
            }
        }, "lock-holder-output");
        drain.setDaemon(true);
        drain.start();
        try {
            String signal;
            try {
                signal = first.get(20, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                signal = "<no output within 20 s>";
            }
            assertThat(signal).as("helper JVM output: %s", output).isEqualTo("locked");

            assertThat(failure(() -> PanelStore.open(data, clock)).kind()).isEqualTo(Kind.ALREADY_RUNNING);

            holder.destroyForcibly().waitFor();
            PanelStore afterCrash = open(data);
            assertThat(afterCrash.list().active()).isEmpty();
        } finally {
            // the helper never outlives the test, whatever happened
            holder.destroyForcibly();
            holder.waitFor(10, TimeUnit.SECONDS);
            drain.join(5_000);
        }
    }

    // ---- concurrent use inside one process ----

    @Test
    void concurrentCreatesOfDistinctNamesAllSucceedAndAreListedOnce() throws Exception {
        PanelStore store = open();
        int count = 16;

        List<Object> results = runConcurrently(count, i -> store.create("Panel " + i).id());

        assertThat(results).doesNotHaveDuplicates().hasSize(count);
        assertThat(store.list().active()).hasSize(count);
        assertThat(store.list().broken()).isEmpty();
    }

    @Test
    void concurrentCreatesOfTheSameNameLetExactlyOneWin() throws Exception {
        PanelStore store = open();

        List<Object> results = runConcurrently(12, i -> store.create(i % 2 == 0 ? "Same" : " SAME ").id());

        assertThat(results.stream().filter(String.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(PanelStoreException.class::isInstance))
                .hasSize(11).allSatisfy(e -> assertThat(((PanelStoreException) e).kind()).isEqualTo(Kind.NAME_CONFLICT));
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    void concurrentSavesOfOnePanelLeaveAReadableFileWithOneOfTheContents() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        PanelContent c = a.panel().content();

        runConcurrently(10, i -> store.saveContent(a.id(), new PanelContent(10 + i, c.inputCableSide(),
                c.outputCableSide(), c.inputCables(), c.outputCables(), c.terminalRow(), c.bottomTerminalRow(),
                c.rails(), c.wires())).panel().id());

        assertThat(store.load(a.id()).panel().content().railWidthModules()).isBetween(10, 19);
        assertThat(store.list().broken()).isEmpty();
        try (Stream<Path> files = Files.list(store.directory())) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactlyInAnyOrder(".lock", a.id() + ".json");
        }
    }

    private interface Task {
        Object run(int i) throws Exception;
    }

    /** Runs {@code count} tasks that all start at the same moment; a failure is returned as its exception. */
    private static List<Object> runConcurrently(int count, Task task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            CountDownLatch ready = new CountDownLatch(count);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Object>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int n = i;
                Callable<Object> call = () -> {
                    ready.countDown();
                    go.await();
                    try {
                        return task.run(n);
                    } catch (PanelStoreException e) {
                        return e;
                    }
                };
                futures.add(pool.submit(call));
            }
            ready.await();
            go.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- stale temp files on open ----

    @Test
    void staleTempFilesAreRemovedOnOpenAndNothingElse() throws Exception {
        Path data = Files.createDirectories(dir.resolve("data"));
        StoredPanel keep = stored(uuid(1), "Keep", base());
        seed(data, keep);
        Files.writeString(data.resolve(uuid(1) + ".abc123.json.tmp"), "{ half");
        Files.writeString(data.resolve("export.xyz.json.tmp"), "");
        Files.writeString(data.resolve("notes.txt"), "mine");
        Files.writeString(data.resolve("other.tmp"), "not ours");
        Files.writeString(data.resolve("broken.json"), "{ nope");

        PanelStore store = open(data);

        try (Stream<Path> files = Files.list(data)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactlyInAnyOrder(
                    ".lock", uuid(1) + ".json", "notes.txt", "other.tmp", "broken.json");
        }
        assertThat(store.list().active()).extracting(StoredPanel::id).containsExactly(uuid(1));
        assertThat(store.list().broken()).extracting(BrokenPanel::fileName).containsExactly("broken.json");
    }

    @Test
    void aTempFileDoesNotTouchTheIntactPanelItBelongsTo() throws Exception {
        Path data = Files.createDirectories(dir.resolve("data"));
        StoredPanel a = stored(uuid(1), "A", base());
        seed(data, a);
        byte[] before = Files.readAllBytes(data.resolve(uuid(1) + ".json"));
        Files.writeString(data.resolve(uuid(1) + ".q.json.tmp"), "{ \"formatVersion\": 1, \"half");

        PanelStore store = open(data);

        assertThat(Files.readAllBytes(data.resolve(uuid(1) + ".json"))).isEqualTo(before);
        assertThat(store.load(uuid(1))).isEqualTo(a);
    }

    @Test
    void aTempEntryThatIsADirectoryIsLeftAlone() throws Exception {
        Path data = Files.createDirectories(dir.resolve("data"));
        Path odd = Files.createDirectory(data.resolve("odd.json.tmp"));
        Files.writeString(odd.resolve("inside"), "x");

        open(data);

        assertThat(odd.resolve("inside")).hasContent("x");
    }

    @Test
    void aTempSymlinkIsNotFollowedOrRemovedTargetIsKept() throws Exception {
        Path data = Files.createDirectories(dir.resolve("data"));
        Path outside = dir.resolve("outside.txt");
        Files.writeString(outside, "precious");
        try {
            Files.createSymbolicLink(data.resolve("x.json.tmp"), outside);
        } catch (UnsupportedOperationException | IOException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "symbolic links are not available");
        }

        open(data);

        assertThat(outside).hasContent("precious");
    }

    // ---- files that are not panels ----

    @Test
    void entriesThatAreNotRegularJsonFilesAreIgnoredByTheListing() throws Exception {
        Path data = Files.createDirectories(dir.resolve("data"));
        Files.createDirectory(data.resolve("folder.json"));
        Files.writeString(data.resolve("readme.txt"), "x");
        Files.writeString(data.resolve("a.JSON.bak"), "x");
        PanelStore store = open(data);

        PanelListing listing = store.list();

        assertThat(listing.active()).isEmpty();
        assertThat(listing.broken()).isEmpty();
    }

    @Test
    void aSymbolicLinkToAValidPanelIsNotListedAndNotWrittenOver() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        Path link = store.directory().resolve(uuid(7) + ".json");
        try {
            Files.createSymbolicLink(link, store.directory().resolve(a.id() + ".json"));
        } catch (UnsupportedOperationException | IOException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "symbolic links are not available");
        }

        PanelListing listing = store.list();

        assertThat(listing.active()).extracting(StoredPanel::id).containsExactly(a.id());
        assertThat(listing.broken()).isEmpty();
        assertThat(failure(() -> store.load(uuid(7))).kind()).isEqualTo(Kind.NOT_FOUND);
    }

    // ---- big files ----

    @Test
    void aFileOverTheSizeLimitIsListedAsTooLargeWithoutHidingThePanels() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        Path huge = store.directory().resolve(uuid(3) + ".json");
        try (RandomAccessFile file = new RandomAccessFile(huge.toFile(), "rw")) {
            file.setLength(PanelStore.MAX_FILE_BYTES + 1);
        }

        PanelListing listing = store.list();

        assertThat(listing.active()).extracting(StoredPanel::id).containsExactly(a.id());
        assertThat(listing.broken()).singleElement().satisfies(b -> {
            assertThat(b.fileName()).isEqualTo(huge.getFileName().toString());
            assertThat(b.reason()).isEqualTo(UnreadableReason.TOO_LARGE);
        });
        PanelStoreException e = failure(() -> store.load(uuid(3)));
        assertThat(e.kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(e.reason()).contains(UnreadableReason.TOO_LARGE);
        assertThat(Files.size(huge)).isEqualTo(PanelStore.MAX_FILE_BYTES + 1);
    }

    @Test
    void anOversizedFileCanBeDeletedFromTheTrashOnlyAfterItIsReadable() throws Exception {
        PanelStore store = open();
        Path huge = store.directory().resolve(uuid(3) + ".json");
        try (RandomAccessFile file = new RandomAccessFile(huge.toFile(), "rw")) {
            file.setLength(PanelStore.MAX_FILE_BYTES + 1);
        }

        assertThat(failure(() -> store.deletePermanently(uuid(3))).kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(huge).exists();
    }

    // ---- broken files are listed and left untouched ----

    @Test
    void brokenFilesAreByteForByteUntouchedByListingAndByMutationsOfOtherPanels() throws Exception {
        PanelStore store = open();
        Path garbage = store.directory().resolve("garbage.json");
        Path mismatch = store.directory().resolve(uuid(4) + ".json");
        Files.writeString(garbage, "{ not json");
        Files.writeString(mismatch, PanelCodec.write(stored(uuid(5), "Other", base())));
        byte[] g = Files.readAllBytes(garbage);
        byte[] m = Files.readAllBytes(mismatch);

        StoredPanel a = store.create("A");
        store.rename(a.id(), "B");
        store.moveToTrash(a.id());
        store.restore(a.id());
        store.list();

        assertThat(Files.readAllBytes(garbage)).isEqualTo(g);
        assertThat(Files.readAllBytes(mismatch)).isEqualTo(m);
        assertThat(store.list().broken()).extracting(BrokenPanel::fileName)
                .containsExactly(uuid(4) + ".json", "garbage.json");
    }

    @Test
    void aBrokenFileCannotBeMutatedAndStaysAsItWas() throws Exception {
        PanelStore store = open();
        String broken = uuid(6);
        Path file = store.directory().resolve(broken + ".json");
        Files.writeString(file, "{ not json");

        assertThat(failure(() -> store.rename(broken, "X")).kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(failure(() -> store.moveToTrash(broken)).kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(failure(() -> store.restore(broken)).kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(failure(() -> store.duplicate(broken, "Y")).kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(file).hasContent("{ not json");
    }

    @Test
    void invalidUtf8IsInvalidFormatAndAnEmptyListingStaysPossible() throws Exception {
        PanelStore store = open();
        Files.write(store.directory().resolve("latin1.json"), new byte[] {'{', (byte) 0xe9, '}'});

        assertThat(store.list().broken()).singleElement()
                .satisfies(b -> assertThat(b.reason()).isEqualTo(UnreadableReason.INVALID_FORMAT));
    }

    @Test
    void brokenFilesAreSortedByFileName() throws Exception {
        PanelStore store = open();
        for (String name : List.of("c.json", "A.json", "b.json")) {
            Files.writeString(store.directory().resolve(name), "x");
        }

        assertThat(store.list().broken()).extracting(BrokenPanel::fileName).containsExactly("A.json", "b.json", "c.json");
    }

    // ---- format versions in files ----

    private void versionFile(Path data, String uuid, String replacement) throws Exception {
        Path file = data.resolve(uuid + ".json");
        Files.writeString(file, Files.readString(file).replace("\"formatVersion\" : 1", replacement));
    }

    @Test
    void aNewerVersionAndAnUnsupportedVersionAreDifferentReasons() throws Exception {
        PanelStore store = open();
        Path data = store.directory();
        StoredPanel newer = store.create("Newer");
        StoredPanel zero = store.create("Zero");
        StoredPanel missing = store.create("Missing");
        StoredPanel text = store.create("Text");
        versionFile(data, newer.id(), "\"formatVersion\" : 2");
        versionFile(data, zero.id(), "\"formatVersion\" : 0");
        versionFile(data, missing.id(), "\"noVersion\" : 1");
        versionFile(data, text.id(), "\"formatVersion\" : \"1\"");

        PanelListing listing = store.list();

        assertThat(listing.active()).isEmpty();
        assertThat(listing.broken()).hasSize(4).allSatisfy(b -> assertThat(b.detail()).isNotBlank());
        assertThat(reasonOf(listing, newer.id())).isEqualTo(UnreadableReason.NEWER_VERSION);
        assertThat(reasonOf(listing, zero.id())).isEqualTo(UnreadableReason.UNSUPPORTED_VERSION);
        assertThat(reasonOf(listing, missing.id())).isEqualTo(UnreadableReason.UNSUPPORTED_VERSION);
        assertThat(reasonOf(listing, text.id())).isEqualTo(UnreadableReason.UNSUPPORTED_VERSION);
    }

    private static UnreadableReason reasonOf(PanelListing listing, String id) {
        return listing.broken().stream().filter(b -> b.fileName().equals(id + ".json")).findFirst().orElseThrow().reason();
    }

    @Test
    void aNewerVersionFileIsNeverRewrittenOrLoadedBestEffort() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        versionFile(store.directory(), a.id(), "\"formatVersion\" : 42");
        byte[] before = Files.readAllBytes(store.directory().resolve(a.id() + ".json"));

        assertThat(failure(() -> store.load(a.id())).reason()).contains(UnreadableReason.NEWER_VERSION);
        assertThat(failure(() -> store.rename(a.id(), "B")).reason()).contains(UnreadableReason.NEWER_VERSION);
        assertThat(failure(() -> store.saveContent(a.id(), a.panel().content())).kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(Files.readAllBytes(store.directory().resolve(a.id() + ".json"))).isEqualTo(before);
    }

    // ---- rename / duplicate / restore edge cases ----

    @Test
    void renameUniquenessIsTrimmedAndCaseInsensitiveAcrossUnicode() throws Exception {
        PanelStore store = open();
        store.create("Щит");
        StoredPanel other = store.create("Other");

        assertThat(failure(() -> store.rename(other.id(), "  щИТ\t")).kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(failure(() -> store.rename(other.id(), "ЩИТ")).kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.rename(other.id(), "Щит 2").name()).isEqualTo("Щит 2");
    }

    @Test
    void aTrashedNameIsNotAConflictButBlocksTheRestoreWhileTaken() throws Exception {
        PanelStore store = open();
        StoredPanel first = store.create("Name");
        store.moveToTrash(first.id());
        StoredPanel second = store.create("name");

        PanelStoreException e = failure(() -> store.restore(first.id()));

        assertThat(e.kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.load(first.id()).isTrashed()).isTrue();
        store.rename(second.id(), "name 2");
        assertThat(store.restore(first.id()).name()).isEqualTo("Name");
        assertThat(store.list().active()).hasSize(2);
    }

    @Test
    void aTrashedPanelMayBeRenamedToATakenNameButThenCannotBeRestoredUntilFree() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        StoredPanel b = store.create("B");
        store.moveToTrash(b.id());
        store.rename(b.id(), "a");

        assertThat(failure(() -> store.restore(b.id())).kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.rename(a.id(), "Z").name()).isEqualTo("Z");
        assertThat(store.restore(b.id()).name()).isEqualTo("a");
    }

    @Test
    void renameOfATrashedPanelStillValidatesTheName() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        store.moveToTrash(a.id());

        PanelStoreException e = failure(() -> store.rename(a.id(), "  "));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).extracting(Violation::code).containsExactly("name.blank");
        assertThat(store.load(a.id()).name()).isEqualTo("A");
    }

    @Test
    void renameKeepsTheTrashStateAndTheContent() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        clock.advance(Duration.ofMinutes(2));
        store.moveToTrash(a.id());

        StoredPanel renamed = store.rename(a.id(), "B");

        assertThat(renamed.isTrashed()).isTrue();
        assertThat(renamed.panel().content()).isEqualTo(a.panel().content());
        assertThat(renamed.metadata().trashedAt()).contains(Instant.parse("2026-11-29T10:02:00Z"));
    }

    @Test
    void duplicateOfAPanelWithAShortCircuitKeepsTheContentAndGivesFreshTimestamps() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        clock.advance(Duration.ofHours(1));

        StoredPanel copy = store.duplicate(a.id(), "A copy");

        assertThat(copy.metadata().createdAt()).isEqualTo(clock.instant());
        assertThat(copy.metadata().createdAt()).isNotEqualTo(a.metadata().createdAt());
        assertThat(copy.isTrashed()).isFalse();
        assertThat(store.load(a.id())).isEqualTo(a);
    }

    @Test
    void duplicateValidatesTheNameAndTheSource() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");

        assertThat(failure(() -> store.duplicate(a.id(), " ")).kind()).isEqualTo(Kind.INVALID);
        assertThat(failure(() -> store.duplicate(uuid(8), "B")).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    void restoreOfAnUnknownPanelIsNotFound() throws Exception {
        assertThat(failure(() -> open().restore(uuid(8))).kind()).isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void deletePermanentlyDoesNotTouchOtherPanelsAndFreesTheNameForever() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        StoredPanel b = store.create("B");
        store.moveToTrash(a.id());
        store.deletePermanently(a.id());

        assertThat(store.create("A").id()).isNotEqualTo(a.id());
        assertThat(store.load(b.id()).name()).isEqualTo("B");
    }

    // ---- export / import ----

    @Test
    void exportAndImportIntoAnotherStoreKeepIdNameAndContent() throws Exception {
        PanelStore source = open(dir.resolve("src"));
        StoredPanel a = source.create("Щит 1");
        Path file = dir.resolve("out").resolve("a.json");
        Files.createDirectories(file.getParent());
        source.exportTo(a.id(), file);
        clock.advance(Duration.ofDays(1));
        PanelStore target = open(dir.resolve("dst"));

        StoredPanel imported = target.importPanel(file, "(імпорт)");

        assertThat(imported.id()).isEqualTo(a.id());
        assertThat(imported.name()).isEqualTo("Щит 1");
        assertThat(imported.panel().content()).isEqualTo(a.panel().content());
        assertThat(imported.metadata().createdAt()).isEqualTo(clock.instant());
        assertThat(target.load(a.id())).isEqualTo(imported);
        assertThat(file).exists();
    }

    @Test
    void exportOfATrashedPanelWritesAnActivePanelAndLeavesTheStoredOneTrashed() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        store.moveToTrash(a.id());
        Path file = dir.resolve("a.json");

        store.exportTo(a.id(), file);

        assertThat(PanelCodec.read(Files.readString(file)).isTrashed()).isFalse();
        assertThat(store.load(a.id()).isTrashed()).isTrue();
    }

    @Test
    void exportReplacesAnExistingFileAndLeavesNoTempFile() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        Path out = Files.createDirectory(dir.resolve("out"));
        Path file = out.resolve("x.json");
        Files.writeString(file, "old content that is much longer than a panel file would be ... ".repeat(2));

        store.exportTo(a.id(), file);

        assertThat(PanelCodec.read(Files.readString(file)).id()).isEqualTo(a.id());
        try (Stream<Path> files = Files.list(out)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly("x.json");
        }
    }

    @Test
    void exportOfAnUnknownPanelOrToAMissingDirectoryFailsWithoutCreatingFiles() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        Path target = dir.resolve("nowhere").resolve("a.json");

        assertThat(failure(() -> store.exportTo(uuid(8), dir.resolve("a.json"))).kind()).isEqualTo(Kind.NOT_FOUND);
        PanelStoreException e = failure(() -> store.exportTo(a.id(), target));
        assertThat(e.kind()).isEqualTo(Kind.IO);
        assertThat(e.operation()).contains(PanelStoreException.Operation.WRITE);
        assertThat(dir.resolve("nowhere")).doesNotExist();
        assertThat(dir.resolve("a.json")).doesNotExist();
    }

    @Test
    void importIntoTheSameStoreGetsANewIdAndAConflictSuffixName() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("A");
        Path file = dir.resolve("a.json");
        store.exportTo(a.id(), file);

        StoredPanel first = store.importPanel(file, "copy");
        StoredPanel second = store.importPanel(file, "copy");
        StoredPanel third = store.importPanel(file, "copy");

        assertThat(first.id()).isNotEqualTo(a.id());
        assertThat(List.of(first.name(), second.name(), third.name())).containsExactly("A copy", "A copy 2", "A copy 3");
        assertThat(Set.of(a.id(), first.id(), second.id(), third.id())).hasSize(4);
        assertThat(store.load(a.id())).isEqualTo(a);
        assertThat(store.list().active()).hasSize(4);
    }

    @Test
    void importNameConflictIsCaseInsensitiveAndIgnoresTrashedPanels() throws Exception {
        PanelStore store = open();
        StoredPanel a = store.create("Щит");
        Path file = dir.resolve("a.json");
        store.exportTo(a.id(), file);
        store.rename(a.id(), "щит");

        assertThat(store.importPanel(file, "копія").name()).isEqualTo("Щит копія");

        store.moveToTrash(a.id());
        StoredPanel other = store.create("Free");
        store.deletePermanently(a.id());
        Path second = dir.resolve("free.json");
        store.exportTo(other.id(), second);
        store.moveToTrash(other.id());
        assertThat(store.importPanel(second, "x").name()).isEqualTo("Free");
    }

    @Test
    void anImportedNameThatNeedsASuffixIsTruncatedToTheLimit() throws Exception {
        PanelStore store = open();
        String longName = "я".repeat(100);
        StoredPanel a = store.create(longName);
        Path file = dir.resolve("a.json");
        store.exportTo(a.id(), file);

        StoredPanel imported = store.importPanel(file, "copy");

        assertThat(imported.name().codePointCount(0, imported.name().length())).isEqualTo(100);
        assertThat(imported.name()).endsWith(" copy").startsWith("я");
    }

    @Test
    void importKeepsAContentWithViolationsButSavingItIsRefused() throws Exception {
        PanelStore store = open();
        StoredPanel valid = store.create("A");
        PanelContent c = valid.panel().content();
        PanelContent invalid = new PanelContent(99, c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
        Path file = dir.resolve("bad.json");
        Files.writeString(file, PanelCodec.write(stored(uuid(2), "Imported", invalid)));

        StoredPanel imported = store.importPanel(file, "x");

        assertThat(imported.panel().content().railWidthModules()).isEqualTo(99);
        assertThat(failure(() -> store.saveContent(imported.id(), imported.panel().content())).kind())
                .isEqualTo(Kind.INVALID);
    }

    @Test
    void importRefusesAPanelWithDuplicateIds() throws Exception {
        PanelStore store = open();
        PanelContent duplicated = Panels.withCables(base(), List.of(inputCable(900, 1), inputCable(900, 1)), List.of());
        Path file = dir.resolve("dup.json");
        Files.writeString(file, PanelCodec.write(stored(uuid(2), "Dup", duplicated)));

        PanelStoreException e = failure(() -> store.importPanel(file, "x"));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).isNotEmpty().allSatisfy(v -> assertThat(v.code()).isEqualTo("id.duplicate"));
        assertThat(store.list().active()).isEmpty();
        assertThat(store.list().broken()).isEmpty();
    }

    @Test
    void importRefusesAPanelIdThatIsAlsoAContentId() throws Exception {
        PanelStore store = open();
        Path file = dir.resolve("clash.json");
        Files.writeString(file, PanelCodec.write(stored(id(900), "Clash", base())));

        PanelStoreException e = failure(() -> store.importPanel(file, "x"));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).extracting(Violation::code).containsOnly("id.duplicate");
    }

    @Test
    void importRefusesAnInvalidName() throws Exception {
        PanelStore store = open();
        Path file = dir.resolve("blank.json");
        Files.writeString(file, PanelCodec.write(stored(uuid(2), "   ", base())));

        PanelStoreException e = failure(() -> store.importPanel(file, "x"));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).extracting(Violation::code).containsExactly("name.blank");
        assertThat(store.list().active()).isEmpty();
    }

    @Test
    void importOfAMalformedIdGetsAFreshUuid() throws Exception {
        PanelStore store = open();
        Path file = dir.resolve("odd.json");
        Files.writeString(file, PanelCodec.write(stored("../../evil", "Odd", base())));

        StoredPanel imported = store.importPanel(file, "x");

        assertThat(imported.id()).matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
        assertThat(store.directory().resolve(imported.id() + ".json")).isRegularFile();
        assertThat(dir.resolve("evil.json")).doesNotExist();
    }

    @Test
    void importOfAnUnreadableFileFailsAndStoresNothing() throws Exception {
        PanelStore store = open();
        Path garbage = dir.resolve("g.json");
        Files.writeString(garbage, "{ nope");
        Path newer = dir.resolve("n.json");
        Files.writeString(newer, "{\"formatVersion\": 7}");

        PanelStoreException g = failure(() -> store.importPanel(garbage, "x"));
        PanelStoreException n = failure(() -> store.importPanel(newer, "x"));
        PanelStoreException missing = failure(() -> store.importPanel(dir.resolve("none.json"), "x"));

        assertThat(g.reason()).contains(UnreadableReason.INVALID_FORMAT);
        assertThat(n.reason()).contains(UnreadableReason.NEWER_VERSION);
        assertThat(missing.kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(missing.reason()).contains(UnreadableReason.IO_ERROR);
        assertThat(store.list().active()).isEmpty();
        assertThat(store.list().broken()).isEmpty();
    }
}
