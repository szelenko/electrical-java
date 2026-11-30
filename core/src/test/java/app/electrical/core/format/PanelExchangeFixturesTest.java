package app.electrical.core.format;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.core.format.PanelFormatException.Kind;
import app.electrical.core.model.StoredPanel;
import app.electrical.core.support.Fixtures;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The shared exchange fixtures ({@code shared/fixtures/panel-exchange}) against the Java reader and writer. */
class PanelExchangeFixturesTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static Path root() {
        return Fixtures.dir().resolve("panel-exchange");
    }

    private static List<String> names(String folder) throws IOException {
        try (Stream<Path> files = Files.list(root().resolve(folder))) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).filter(n -> !n.equals("expected.json"))
                    .sorted().toList();
        }
    }

    static List<String> validFiles() throws IOException {
        return names("valid");
    }

    static List<String> invalidFiles() throws IOException {
        return names("invalid");
    }

    private static String text(String folder, String name) throws IOException {
        return Files.readString(root().resolve(folder).resolve(name));
    }

    private static Kind kindOf(String folder, String name) throws IOException {
        byte[] bytes = Files.readAllBytes(root().resolve(folder).resolve(name));
        try {
            PanelCodec.read(new java.io.ByteArrayInputStream(bytes));
        } catch (PanelFormatException e) {
            return e.kind();
        }
        return null;
    }

    @Test
    void theFixtureFoldersAreNotEmpty() throws IOException {
        assertThat(validFiles()).contains("full.json", "minimal.json", "short-circuit.json", "trashed.json");
        assertThat(invalidFiles()).isNotEmpty();
    }

    @ParameterizedTest
    @MethodSource("validFiles")
    void aValidFileIsReadAndWrittenBackAsTheSameJson(String name) throws Exception {
        String original = text("valid", name);

        StoredPanel panel = PanelCodec.read(original);
        String written = PanelCodec.write(panel);

        assertThat(JSON.readTree(written)).isEqualTo(JSON.readTree(original));
        assertThat(PanelCodec.read(written)).isEqualTo(panel);
    }

    @ParameterizedTest
    @MethodSource("validFiles")
    void aValidFileIsWrittenBackWithTheSameKeyOrder(String name) throws Exception {
        String original = text("valid", name);

        String written = PanelCodec.write(PanelCodec.read(original));

        assertThat(keyPaths(JSON.readTree(written))).isEqualTo(keyPaths(JSON.readTree(original)));
    }

    private static List<String> keyPaths(JsonNode node) {
        List<String> out = new ArrayList<>();
        collect(node, "", out);
        return out;
    }

    private static void collect(JsonNode node, String path, List<String> out) {
        if (node.isObject()) {
            node.fieldNames().forEachRemaining(key -> {
                out.add(path + "/" + key);
                collect(node.get(key), path + "/" + key, out);
            });
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                collect(node.get(i), path + "[" + i + "]", out);
            }
        }
    }

    @Test
    void theTrashedFileKeepsItsTrashedAt() throws Exception {
        StoredPanel panel = PanelCodec.read(text("valid", "trashed.json"));

        assertThat(panel.metadata().trashedAt()).contains(Instant.parse("2026-11-30T08:00:00Z"));
        assertThat(JSON.readTree(PanelCodec.write(panel)).path("trashedAt").asText()).isEqualTo("2026-11-30T08:00:00Z");
    }

    @Test
    void anActiveFileHasNoTrashedAt() throws Exception {
        StoredPanel panel = PanelCodec.read(text("valid", "minimal.json"));

        assertThat(panel.metadata().trashedAt()).isEmpty();
        assertThat(JSON.readTree(PanelCodec.write(panel)).has("trashedAt")).isFalse();
    }

    @ParameterizedTest
    @MethodSource("invalidFiles")
    void anInvalidFileIsRejectedByTheReader(String name) throws IOException {
        assertThat(kindOf("invalid", name)).as(name).isNotNull();
    }

    @Test
    void invalidFilesAreRejectedWithTheKindOfTheirCause() throws IOException {
        assertThat(kindOf("invalid", "newer-format-version.json")).isEqualTo(Kind.NEWER_VERSION);
        assertThat(kindOf("invalid", "older-format-version.json")).isEqualTo(Kind.UNSUPPORTED_VERSION);
        assertThat(kindOf("invalid", "missing-format-version.json")).isEqualTo(Kind.UNSUPPORTED_VERSION);
        assertThat(kindOf("invalid", "format-version-not-an-integer.json")).isEqualTo(Kind.UNSUPPORTED_VERSION);
        assertThat(kindOf("invalid", "duplicate-key.json")).isEqualTo(Kind.MALFORMED_JSON);
        assertThat(kindOf("invalid", "trailing-data.json")).isEqualTo(Kind.MALFORMED_JSON);
        assertThat(kindOf("invalid", "unknown-property-top-level.json")).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(kindOf("invalid", "unknown-property-layout-version.json")).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(kindOf("invalid", "missing-property-envelope.json")).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(kindOf("invalid", "wrong-type-number-as-string.json")).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(kindOf("invalid", "decimal-number-literal.json")).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(kindOf("invalid", "bad-timestamp.json")).isEqualTo(Kind.INVALID_STRUCTURE);
        assertThat(kindOf("invalid", "bad-enum-cable-side.json")).isEqualTo(Kind.INVALID_STRUCTURE);
    }

    @Test
    void everyInvalidFileIsDocumentedInTheExpectedList() throws IOException {
        JsonNode expected = JSON.readTree(text("invalid", "expected.json"));

        for (String name : invalidFiles()) {
            assertThat(expected.has(name)).as(name).isTrue();
        }
    }

    // ---- strict timestamps (read through the envelope: createdAt) ----

    private static String withCreatedAt(String value) throws IOException {
        ObjectNode root = (ObjectNode) JSON.readTree(text("valid", "minimal.json"));
        root.put("createdAt", value);
        return JSON.writeValueAsString(root);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-11-26T20:15:00Z", "2026-11-26T20:15:00.0Z", "2026-11-26T20:15:00.000Z",
            "2026-11-26T20:15:00.000000000Z", "2026-11-26T20:15:00.00Z"})
    void aTimestampWithZAndAZeroFractionOfUpToNineDigitsIsAccepted(String value) throws Exception {
        StoredPanel panel = PanelCodec.read(withCreatedAt(value));

        assertThat(panel.metadata().createdAt()).isEqualTo(Instant.parse("2026-11-26T20:15:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-11-26T20:15:00+00:00", "2026-11-26T20:15:00+02:00", "2026-11-26T22:15:00+02:00",
            "2026-11-26t20:15:00Z", "2026-11-26T20:15:00z", "2026-11-26T20:15:00.5Z", "2026-11-26T20:15:00.000000001Z",
            "2026-11-26T20:15:00.0000000000Z", "2026-11-26T20:15:00.Z", "2026-11-26T20:15Z", "2026-11-26T20:15:00",
            "2026-11-26 20:15:00Z", " 2026-11-26T20:15:00Z", "2026-11-26T20:15:00Z ", "2026-13-26T20:15:00Z", ""})
    void aTimestampWithAnOffsetLowercaseLettersANonZeroFractionOrTooManyDigitsIsRejected(String value) throws Exception {
        String json = withCreatedAt(value);

        assertThatThrownBy(() -> PanelCodec.read(json)).isInstanceOfSatisfying(PanelFormatException.class,
                e -> assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE));
    }

    @Test
    void aNonStringTimestampIsRejected() throws Exception {
        ObjectNode root = (ObjectNode) JSON.readTree(text("valid", "minimal.json"));
        root.put("createdAt", 1764184500);

        assertThatThrownBy(() -> PanelCodec.read(JSON.writeValueAsString(root))).isInstanceOfSatisfying(PanelFormatException.class,
                e -> assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE));
    }

    @Test
    void trashedAtIsHeldToTheSameStrictShape() throws Exception {
        ObjectNode root = (ObjectNode) JSON.readTree(text("valid", "trashed.json"));
        root.put("trashedAt", "2026-11-30T10:00:00+02:00");

        assertThatThrownBy(() -> PanelCodec.read(JSON.writeValueAsString(root))).isInstanceOfSatisfying(PanelFormatException.class,
                e -> assertThat(e.kind()).isEqualTo(Kind.INVALID_STRUCTURE));
    }
}
