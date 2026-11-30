package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelMetadata;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.support.Fixtures;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The bundle entry-name rule against the cases shared with the web backend. */
class BundleEntryNamesTest {

    private static final JsonNode CASES = Fixtures.json("panel-exchange/entry-names.json");

    @TempDir
    Path dir;

    static Stream<Arguments> cases() {
        List<Arguments> args = new ArrayList<>();
        for (JsonNode c : CASES.get("cases")) {
            args.add(Arguments.of(c.get("name").asText(), c.get("entry").asText()));
        }
        return args.stream();
    }

    static Stream<Arguments> dedupGroups() {
        List<Arguments> args = new ArrayList<>();
        int i = 0;
        for (JsonNode d : CASES.get("dedup")) {
            List<String> names = new ArrayList<>();
            d.get("names").forEach(n -> names.add(n.asText()));
            List<String> entries = new ArrayList<>();
            d.get("entries").forEach(n -> entries.add(n.asText()));
            args.add(Arguments.of(i++, names, entries));
        }
        return args.stream();
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("cases")
    void everySharedCaseGivesTheExpectedEntryStem(String name, String expectedEntry) {
        assertThat(FileNames.bundleEntryStem(name) + ".json").isEqualTo(expectedEntry);
    }

    @ParameterizedTest(name = "group {0}")
    @MethodSource("dedupGroups")
    void everySharedDedupGroupGivesTheExpectedEntriesInOrder(int group, List<String> names, List<String> expected)
            throws Exception {
        try (PanelStore store = PanelStore.open(dir.resolve("data" + group))) {
            var content = store.create("seed").panel().content();
            List<StoredPanel> panels = new ArrayList<>();
            for (String name : names) {
                panels.add(new StoredPanel(new Panel(UUID.randomUUID().toString(), name, content),
                        PanelMetadata.created(Instant.parse("2026-01-01T00:00:00Z"))));
            }

            var written = ZipSupport.read(PanelBundle.write(panels));

            assertThat(written.keySet()).containsExactlyElementsOf(expected);
        }
    }

    @Test
    void theFixtureHasCasesAndDedupGroups() {
        assertThat(CASES.get("cases").size()).isGreaterThan(20);
        assertThat(CASES.get("dedup").size()).isGreaterThan(3);
    }
}
