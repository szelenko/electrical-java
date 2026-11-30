package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.StoredPanel;
import app.electrical.core.support.Fixtures;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Importing the shared exchange fixtures and the name-suffix rule shared with the web backend. */
class PanelStoreExchangeImportTest {

    @TempDir
    Path dir;

    private PanelStore store;

    @AfterEach
    void close() {
        if (store != null) {
            store.close();
        }
    }

    private PanelStore open() throws Exception {
        store = PanelStore.open(dir.resolve("data"));
        return store;
    }

    private static Path fixture(String name) {
        return Fixtures.dir().resolve("panel-exchange/valid").resolve(name);
    }

    @Test
    void theFullExchangeFileIsImportedWithItsIdAndName() throws Exception {
        StoredPanel imported = open().importPanel(fixture("full.json"), "(імпорт)");

        assertThat(imported.name()).isEqualTo("Повний щит: all kinds");
        assertThat(store.load(imported.id())).isEqualTo(imported);
        assertThat(store.list().active()).hasSize(1);
    }

    @Test
    void importingTheSameFileTwiceSuffixesTheSecondNameAndGivesItANewId() throws Exception {
        PanelStore s = open();
        StoredPanel first = s.importPanel(fixture("full.json"), "(імпорт)");

        StoredPanel second = s.importPanel(fixture("full.json"), "(імпорт)");
        StoredPanel third = s.importPanel(fixture("full.json"), "(імпорт)");

        assertThat(first.name()).isEqualTo("Повний щит: all kinds");
        assertThat(second.name()).isEqualTo("Повний щит: all kinds (імпорт)");
        assertThat(third.name()).isEqualTo("Повний щит: all kinds (імпорт) 2");
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(third.id()).isNotIn(first.id(), second.id());
    }

    @Test
    void aTruncatedNameLosesItsTrailingWhitespaceBeforeTheSuffix() throws Exception {
        PanelStore s = open();
        String name = "a".repeat(94) + " " + "b".repeat(5);
        StoredPanel original = s.create(name);
        Path file = dir.resolve("out.json");
        s.exportTo(original.id(), file);

        StoredPanel imported = s.importPanel(file, "copy");

        assertThat(imported.name()).isEqualTo("a".repeat(94) + " copy");
        assertThat(imported.name()).doesNotContain("  ");
    }

    @Test
    void aTruncatedNameIsCutAtTheLimitWhenNoWhitespaceIsAtTheCut() throws Exception {
        PanelStore s = open();
        String name = "c".repeat(100);
        StoredPanel original = s.create(name);
        Path file = dir.resolve("out.json");
        s.exportTo(original.id(), file);

        StoredPanel imported = s.importPanel(file, "copy");

        assertThat(imported.name()).isEqualTo("c".repeat(95) + " copy");
    }

    @Test
    void aBrokenFileIsRejectedAndNothingIsStored() throws Exception {
        PanelStore s = open();
        Path bad = dir.resolve("bad.json");
        Files.copy(Fixtures.dir().resolve("panel-exchange/invalid/unknown-property-top-level.json"), bad);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> s.importPanel(bad, "x"))
                .isInstanceOf(PanelStoreException.class);

        assertThat(s.list().active()).isEmpty();
    }
}
