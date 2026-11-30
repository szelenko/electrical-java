package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.core.model.CableWire;
import app.electrical.core.model.Endpoint;
import app.electrical.core.model.InputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.model.Wire;
import app.electrical.core.model.WireColour;
import app.electrical.core.model.CrossSection;
import app.electrical.core.model.CableSide;
import app.electrical.core.format.PanelCodec;
import app.electrical.core.storage.PanelStoreException.Kind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PanelStoreTest {

    /** A clock the test moves by hand. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-11-29T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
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
    private PanelStore store;

    @BeforeEach
    void open() throws Exception {
        store = PanelStore.open(dir.resolve("data"), clock);
    }

    private StoredPanel create(String name) throws Exception {
        clock.advance(Duration.ofSeconds(1));
        return store.create(name);
    }

    private static PanelStoreException failure(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        return org.assertj.core.api.Assertions.catchThrowableOfType(PanelStoreException.class, call);
    }

    // ---- create ----

    @Test
    void openCreatesTheDirectory() {
        assertThat(store.directory()).isDirectory();
    }

    @Test
    void createWritesOneFileNamedByIdWithTheDefaultContent() throws Exception {
        StoredPanel created = store.create("  Щит 1  ");

        assertThat(created.name()).isEqualTo("Щит 1");
        assertThat(store.directory().resolve(created.id() + ".json")).isRegularFile();
        PanelContent content = created.panel().content();
        assertThat(content.railWidthModules()).isEqualTo(60);
        assertThat(content.inputCableSide()).isEqualTo(CableSide.TOP);
        assertThat(content.outputCableSide()).isEqualTo(CableSide.BOTTOM);
        assertThat(content.rails()).isEmpty();
        assertThat(content.inputCables()).hasSize(1);
        InputCable cable = content.inputCables().get(0);
        assertThat(cable.voltageTenths()).isEqualTo(2300);
        assertThat(cable.frequencyHundredths()).isEqualTo(5000);
        assertThat(cable.crossSectionHundredths()).isEqualTo(400);
        assertThat(cable.wires()).extracting(CableWire::colour).containsExactly(WireColour.BROWN, WireColour.BLUE);
        assertThat(store.load(created.id())).isEqualTo(created);
    }

    @Test
    void createStampsTheTimestamps() throws Exception {
        StoredPanel created = create("A");

        assertThat(created.metadata().createdAt()).isEqualTo(clock.instant());
        assertThat(created.metadata().updatedAt()).isEqualTo(clock.instant());
        assertThat(created.isTrashed()).isFalse();
    }

    @Test
    void createRefusesABlankName() {
        PanelStoreException e = failure(() -> store.create("   "));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).extracting(v -> v.code()).containsExactly("name.blank");
    }

    @Test
    void createRefusesATooLongNameAndControlCharacters() {
        assertThat(failure(() -> store.create("x".repeat(101))).violations())
                .extracting(v -> v.code()).containsExactly("name.too_long");
        assertThat(failure(() -> store.create("a\u0007b")).violations())
                .extracting(v -> v.code()).containsExactly("name.control_characters");
    }

    @Test
    void createRefusesADuplicateNameIgnoringCaseAndSurroundingSpaces() throws Exception {
        create("Щит");

        assertThat(failure(() -> store.create(" щит ")).kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    void aNameOfATrashedPanelIsFreeAgain() throws Exception {
        StoredPanel first = create("Щит");
        store.moveToTrash(first.id());

        StoredPanel second = create("щит");

        assertThat(second.id()).isNotEqualTo(first.id());
    }

    // ---- rename ----

    @Test
    void renameChangesTheNameAndUpdatedAt() throws Exception {
        StoredPanel created = create("A");
        clock.advance(Duration.ofMinutes(5));

        StoredPanel renamed = store.rename(created.id(), " B ");

        assertThat(renamed.name()).isEqualTo("B");
        assertThat(renamed.metadata().updatedAt()).isEqualTo(clock.instant());
        assertThat(renamed.metadata().createdAt()).isEqualTo(created.metadata().createdAt());
        assertThat(store.load(created.id()).name()).isEqualTo("B");
    }

    @Test
    void renameToTheSameNameWithOtherCaseIsAllowedForThePanelItself() throws Exception {
        StoredPanel created = create("abc");

        assertThat(store.rename(created.id(), "ABC").name()).isEqualTo("ABC");
    }

    @Test
    void renameToAnotherPanelsNameConflicts() throws Exception {
        create("A");
        StoredPanel b = create("B");

        PanelStoreException e = failure(() -> store.rename(b.id(), "a"));

        assertThat(e.kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.load(b.id()).name()).isEqualTo("B");
    }

    @Test
    void renameOfATrashedPanelSkipsTheUniquenessCheck() throws Exception {
        create("A");
        StoredPanel b = create("B");
        store.moveToTrash(b.id());

        assertThat(store.rename(b.id(), "A").name()).isEqualTo("A");
    }

    @Test
    void renameRefusesAnInvalidNameAndAnUnknownPanel() throws Exception {
        StoredPanel a = create("A");

        assertThat(failure(() -> store.rename(a.id(), "")).kind()).isEqualTo(Kind.INVALID);
        assertThat(failure(() -> store.rename("00000000-0000-4000-8000-000000000001", "X")).kind())
                .isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void anIdThatIsNotAUuidNeverReachesTheFileSystem() throws Exception {
        Files.writeString(dir.resolve("secret.json"), "{}");

        assertThat(failure(() -> store.load("../secret")).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(failure(() -> store.deletePermanently("../secret")).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(dir.resolve("secret.json")).exists();
    }

    // ---- duplicate ----

    @Test
    void duplicateCopiesTheContentUnderANewIdAndName() throws Exception {
        StoredPanel a = create("A");

        StoredPanel copy = store.duplicate(a.id(), "A (copy)");

        assertThat(copy.id()).isNotEqualTo(a.id());
        assertThat(copy.panel().content()).isEqualTo(a.panel().content());
        assertThat(store.list().active()).hasSize(2);
    }

    @Test
    void duplicateConflictsOnTheNameAndRefusesATrashedSource() throws Exception {
        StoredPanel a = create("A");

        assertThat(failure(() -> store.duplicate(a.id(), "a")).kind()).isEqualTo(Kind.NAME_CONFLICT);
        store.moveToTrash(a.id());
        assertThat(failure(() -> store.duplicate(a.id(), "B")).kind()).isEqualTo(Kind.IN_TRASH);
    }

    // ---- trash ----

    @Test
    void moveToTrashKeepsTheFileAndMarksTheMetadata() throws Exception {
        StoredPanel a = create("A");
        clock.advance(Duration.ofMinutes(1));

        store.moveToTrash(a.id());

        PanelListing listing = store.list();
        assertThat(listing.active()).isEmpty();
        assertThat(listing.trashed()).hasSize(1);
        assertThat(listing.trashed().get(0).metadata().trashedAt()).contains(clock.instant());
        assertThat(store.directory().resolve(a.id() + ".json")).isRegularFile();
    }

    @Test
    void moveToTrashOfATrashedOrUnknownPanelFails() throws Exception {
        StoredPanel a = create("A");
        store.moveToTrash(a.id());

        assertThat(failure(() -> store.moveToTrash(a.id())).kind()).isEqualTo(Kind.IN_TRASH);
        assertThat(failure(() -> store.moveToTrash("00000000-0000-4000-8000-000000000001")).kind())
                .isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void restoreBringsThePanelBackAndKeepsUpdatedAt() throws Exception {
        StoredPanel a = create("A");
        store.moveToTrash(a.id());
        clock.advance(Duration.ofHours(1));

        StoredPanel restored = store.restore(a.id());

        assertThat(restored.isTrashed()).isFalse();
        assertThat(restored.metadata().updatedAt()).isEqualTo(a.metadata().updatedAt());
        assertThat(store.list().active()).extracting(StoredPanel::id).containsExactly(a.id());
        assertThat(store.list().trashed()).isEmpty();
    }

    @Test
    void restoreConflictsWhileAnActivePanelHasTheName() throws Exception {
        StoredPanel a = create("A");
        store.moveToTrash(a.id());
        create("a");

        assertThat(failure(() -> store.restore(a.id())).kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.load(a.id()).isTrashed()).isTrue();
    }

    @Test
    void restoreOfAnActivePanelFails() throws Exception {
        StoredPanel a = create("A");

        assertThat(failure(() -> store.restore(a.id())).kind()).isEqualTo(Kind.NOT_IN_TRASH);
    }

    @Test
    void deletePermanentlyRemovesTheFileOfATrashedPanel() throws Exception {
        StoredPanel a = create("A");
        store.moveToTrash(a.id());

        store.deletePermanently(a.id());

        assertThat(store.directory().resolve(a.id() + ".json")).doesNotExist();
        assertThat(store.list().trashed()).isEmpty();
        assertThat(failure(() -> store.load(a.id())).kind()).isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void deletePermanentlyRefusesAnActiveOrUnknownPanel() throws Exception {
        StoredPanel a = create("A");

        assertThat(failure(() -> store.deletePermanently(a.id())).kind()).isEqualTo(Kind.NOT_IN_TRASH);
        assertThat(store.directory().resolve(a.id() + ".json")).exists();
        assertThat(failure(() -> store.deletePermanently("00000000-0000-4000-8000-000000000001")).kind())
                .isEqualTo(Kind.NOT_FOUND);
    }

    // ---- listing order ----

    @Test
    void activeAreOrderedByUpdatedAtDescendingAndTrashByTrashedAtDescending() throws Exception {
        StoredPanel a = create("A");
        StoredPanel b = create("B");
        StoredPanel c = create("C");
        clock.advance(Duration.ofMinutes(1));
        store.rename(a.id(), "A2");

        assertThat(store.list().active()).extracting(StoredPanel::id).containsExactly(a.id(), c.id(), b.id());

        store.moveToTrash(b.id());
        clock.advance(Duration.ofSeconds(1));
        store.moveToTrash(c.id());
        assertThat(store.list().trashed()).extracting(StoredPanel::id).containsExactly(c.id(), b.id());
    }

    // ---- save ----

    @Test
    void saveContentReplacesTheContentAndTouchesUpdatedAt() throws Exception {
        StoredPanel a = create("A");
        clock.advance(Duration.ofMinutes(1));
        PanelContent changed = withRailWidth(a.panel().content(), 24);

        SaveResult result = store.saveContent(a.id(), changed);

        assertThat(result.shortCircuits()).isEmpty();
        assertThat(result.panel().metadata().updatedAt()).isEqualTo(clock.instant());
        assertThat(store.load(a.id()).panel().content().railWidthModules()).isEqualTo(24);
        assertThat(store.load(a.id()).name()).isEqualTo("A");
    }

    @Test
    void saveContentRefusesViolationsAndLeavesTheFileUntouched() throws Exception {
        StoredPanel a = create("A");
        PanelContent invalid = withRailWidth(a.panel().content(), 61);
        byte[] before = Files.readAllBytes(store.directory().resolve(a.id() + ".json"));

        PanelStoreException e = failure(() -> store.saveContent(a.id(), invalid));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).isNotEmpty();
        assertThat(Files.readAllBytes(store.directory().resolve(a.id() + ".json"))).isEqualTo(before);
    }

    @Test
    void saveContentWithAShortCircuitSavesAndReturnsTheWarning() throws Exception {
        StoredPanel a = create("A");
        String w1 = a.panel().content().inputCables().get(0).wires().get(0).id();
        String w2 = a.panel().content().inputCables().get(0).wires().get(1).id();
        Wire wire = new Wire("00000000-0000-4000-8000-0000000000aa", WireColour.RED, CrossSection.MM2_4,
                new Endpoint.CableWireRef(w1), new Endpoint.CableWireRef(w2), List.of());
        PanelContent shorted = withWires(a.panel().content(), List.of(wire));

        SaveResult result = store.saveContent(a.id(), shorted);

        assertThat(result.shortCircuits()).hasSize(1);
        assertThat(store.load(a.id()).panel().content().wires()).hasSize(1);
    }

    @Test
    void saveContentOfATrashedPanelFails() throws Exception {
        StoredPanel a = create("A");
        store.moveToTrash(a.id());

        assertThat(failure(() -> store.saveContent(a.id(), a.panel().content())).kind()).isEqualTo(Kind.IN_TRASH);
    }

    // ---- atomic writes ----

    @Test
    void aWriteLeavesNoTempFileBehind() throws Exception {
        StoredPanel a = create("A");
        store.rename(a.id(), "B");

        try (Stream<Path> files = Files.list(store.directory())) {
            assertThat(files.map(p -> p.getFileName().toString()).filter(n -> !n.equals(".lock")))
                    .containsExactly(a.id() + ".json");
        }
    }

    @Test
    void aFailedWriteKeepsTheOldFileAndRemovesTheTempFile() throws Exception {
        StoredPanel a = create("A");
        byte[] before = Files.readAllBytes(store.directory().resolve(a.id() + ".json"));
        // a read-only directory makes the temp file creation fail before the move
        store.directory().toFile().setWritable(false);
        PanelStoreException e;
        try {
            e = failure(() -> store.rename(a.id(), "B"));
        } finally {
            store.directory().toFile().setWritable(true);
        }

        assertThat(e.kind()).isEqualTo(Kind.IO);
        assertThat(Files.readAllBytes(store.directory().resolve(a.id() + ".json"))).isEqualTo(before);
    }

    @Test
    void aStaleTempFileIsIgnoredByTheListing() throws Exception {
        StoredPanel a = create("A");
        Files.writeString(store.directory().resolve(a.id() + ".json.tmp"), "{ half");

        PanelListing listing = store.list();

        assertThat(listing.active()).hasSize(1);
        assertThat(listing.broken()).isEmpty();
    }

    // ---- broken files ----

    @Test
    void corruptFilesAreListedAsBrokenAndDoNotHideTheRest() throws Exception {
        StoredPanel a = create("A");
        Files.writeString(store.directory().resolve("garbage.json"), "{ not json");
        Files.write(store.directory().resolve("binary.json"), new byte[] {0, 1, (byte) 0xff, 0x7f});
        Files.writeString(store.directory().resolve("empty.json"), "");

        PanelListing listing = store.list();

        assertThat(listing.active()).extracting(StoredPanel::id).containsExactly(a.id());
        assertThat(listing.broken()).extracting(BrokenPanel::fileName)
                .containsExactly("binary.json", "empty.json", "garbage.json");
        assertThat(listing.broken()).extracting(BrokenPanel::reason).containsOnly(UnreadableReason.INVALID_FORMAT);
    }

    @Test
    void aNewerFormatVersionIsReportedAsSuch() throws Exception {
        StoredPanel a = create("A");
        Path file = store.directory().resolve(a.id() + ".json");
        Files.writeString(file, Files.readString(file).replace("\"formatVersion\" : 1", "\"formatVersion\" : 99"));

        PanelListing listing = store.list();

        assertThat(listing.active()).isEmpty();
        assertThat(listing.broken()).singleElement().satisfies(b -> {
            assertThat(b.reason()).isEqualTo(UnreadableReason.NEWER_VERSION);
            assertThat(b.fileName()).isEqualTo(a.id() + ".json");
        });
        PanelStoreException e = failure(() -> store.load(a.id()));
        assertThat(e.kind()).isEqualTo(Kind.UNREADABLE);
        assertThat(e.reason()).contains(UnreadableReason.NEWER_VERSION);
    }

    @Test
    void aFileWhoseIdDiffersFromItsNameIsBroken() throws Exception {
        StoredPanel a = create("A");
        Files.copy(store.directory().resolve(a.id() + ".json"),
                store.directory().resolve("00000000-0000-4000-8000-000000000009.json"));

        PanelListing listing = store.list();

        assertThat(listing.active()).hasSize(1);
        assertThat(listing.broken()).singleElement()
                .satisfies(b -> assertThat(b.reason()).isEqualTo(UnreadableReason.ID_MISMATCH));
    }

    @Test
    void aBrokenFileDoesNotBlockMutationsOfOtherPanels() throws Exception {
        Files.writeString(store.directory().resolve("garbage.json"), "}{");

        StoredPanel a = store.create("A");

        assertThat(store.rename(a.id(), "B").name()).isEqualTo("B");
        store.moveToTrash(a.id());
        assertThat(store.list().trashed()).hasSize(1);
    }

    @Test
    void aPanelWithViolationsStillLoadsAndListsButCannotBeSaved() throws Exception {
        StoredPanel a = create("A");
        Path file = store.directory().resolve(a.id() + ".json");
        Files.writeString(file, Files.readString(file).replace("\"railWidthModules\" : 60",
                "\"railWidthModules\" : 99"), StandardCharsets.UTF_8);

        assertThat(store.list().active()).hasSize(1);
        StoredPanel loaded = store.load(a.id());
        assertThat(app.electrical.core.validation.PanelValidator.validate(loaded.panel())).isNotEmpty();
        assertThat(failure(() -> store.saveContent(a.id(), loaded.panel().content())).kind())
                .isEqualTo(Kind.INVALID);
    }

    @Test
    void theFileIsTheCodecFormat() throws Exception {
        StoredPanel a = create("A");

        String json = Files.readString(store.directory().resolve(a.id() + ".json"), StandardCharsets.UTF_8);

        assertThat(PanelCodec.read(json)).isEqualTo(a);
    }

    // ---- create from content ("save as") ----

    @Test
    void createFromWritesANewPanelWithANewIdAndTheGivenContent() throws Exception {
        StoredPanel a = create("A");
        PanelContent edited = withRailWidth(a.panel().content(), 24);

        SaveResult result = store.createFrom("  Копія ", edited);

        StoredPanel copy = result.panel();
        assertThat(copy.id()).isNotEqualTo(a.id());
        assertThat(copy.name()).isEqualTo("Копія");
        assertThat(copy.panel().content()).isEqualTo(edited);
        assertThat(result.shortCircuits()).isEmpty();
        assertThat(store.directory().resolve(copy.id() + ".json")).isRegularFile();
        assertThat(store.load(copy.id())).isEqualTo(copy);
        assertThat(store.load(a.id()).panel().content().railWidthModules()).as("the original is untouched")
                .isEqualTo(a.panel().content().railWidthModules());
    }

    @Test
    void createFromRefusesANameThatIsTakenIgnoringCaseAndWhitespace() throws Exception {
        StoredPanel a = create("Щит");

        PanelStoreException e = failure(() -> store.createFrom(" щИТ ", a.panel().content()));

        assertThat(e.kind()).isEqualTo(Kind.NAME_CONFLICT);
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    void createFromRefusesABlankName() throws Exception {
        StoredPanel a = create("A");

        PanelStoreException e = failure(() -> store.createFrom("  ", a.panel().content()));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).extracting(v -> v.code()).containsExactly("name.blank");
    }

    @Test
    void createFromRefusesContentWithViolationsAndWritesNothing() throws Exception {
        StoredPanel a = create("A");
        PanelContent invalid = withRailWidth(a.panel().content(), 61);

        PanelStoreException e = failure(() -> store.createFrom("B", invalid));

        assertThat(e.kind()).isEqualTo(Kind.INVALID);
        assertThat(e.violations()).isNotEmpty();
        assertThat(store.list().active()).extracting(StoredPanel::name).containsExactly("A");
    }

    @Test
    void createFromWithAShortCircuitSavesAndReportsIt() throws Exception {
        StoredPanel a = create("A");
        String w1 = a.panel().content().inputCables().get(0).wires().get(0).id();
        String w2 = a.panel().content().inputCables().get(0).wires().get(1).id();
        Wire wire = new Wire("00000000-0000-4000-8000-0000000000aa", WireColour.RED, CrossSection.MM2_4,
                new Endpoint.CableWireRef(w1), new Endpoint.CableWireRef(w2), List.of());

        SaveResult result = store.createFrom("Копія", withWires(a.panel().content(), List.of(wire)));

        assertThat(result.shortCircuits()).hasSize(1);
        assertThat(store.load(result.panel().id()).panel().content().wires()).hasSize(1);
    }

    // ---- empty trash ----

    @Test
    void emptyTrashDeletesEveryTrashedPanelAndKeepsTheActiveOnes() throws Exception {
        StoredPanel keep = create("Keep");
        StoredPanel a = create("A");
        StoredPanel b = create("B");
        store.moveToTrash(a.id());
        store.moveToTrash(b.id());

        int deleted = store.emptyTrash();

        assertThat(deleted).isEqualTo(2);
        assertThat(store.list().trashed()).isEmpty();
        assertThat(store.directory().resolve(a.id() + ".json")).doesNotExist();
        assertThat(store.directory().resolve(b.id() + ".json")).doesNotExist();
        assertThat(store.list().active()).extracting(StoredPanel::id).containsExactly(keep.id());
    }

    @Test
    void emptyTrashOfAnEmptyTrashDeletesNothing() throws Exception {
        create("A");

        assertThat(store.emptyTrash()).isZero();
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    void emptyTrashTriesEveryPanelThrowsTheFirstFailureAndAddsTheOthersAsSuppressed() throws Exception {
        StoredPanel a = create("A");
        StoredPanel b = create("B");
        StoredPanel c = create("C");
        for (StoredPanel p : List.of(a, b, c)) {
            store.moveToTrash(p.id());
        }
        Path data = store.directory();
        // a directory that cannot be modified: every delete fails
        java.io.File folder = data.toFile();
        assertThat(folder.setWritable(false)).isTrue();
        try {
            org.junit.jupiter.api.Assumptions.assumeFalse(Files.isWritable(data), "running with root rights");

            PanelStoreException e = failure(() -> store.emptyTrash());

            assertThat(e.kind()).isEqualTo(Kind.IO);
            assertThat(e.getSuppressed()).as("all three were tried: the first is thrown, two are suppressed")
                    .hasSize(2).allSatisfy(s -> assertThat(((PanelStoreException) s).kind()).isEqualTo(Kind.IO));
        } finally {
            folder.setWritable(true);
        }
        assertThat(store.list().trashed()).hasSize(3);
        // once the problem is gone the next attempt succeeds
        assertThat(store.emptyTrash()).isEqualTo(3);
    }

    // ---- helpers ----

    private static PanelContent withRailWidth(PanelContent c, int width) {
        return new PanelContent(width, c.inputCableSide(), c.outputCableSide(), c.inputCables(), c.outputCables(),
                c.terminalRow(), c.bottomTerminalRow(), c.rails(), c.wires());
    }

    private static PanelContent withWires(PanelContent c, List<Wire> wires) {
        return new PanelContent(c.railWidthModules(), c.inputCableSide(), c.outputCableSide(), c.inputCables(),
                c.outputCables(), c.terminalRow(), c.bottomTerminalRow(), c.rails(), wires);
    }
}
