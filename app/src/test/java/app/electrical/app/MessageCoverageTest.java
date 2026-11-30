package app.electrical.app;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.app.i18n.Messages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every text the code can ask for exists in both languages: the violation codes of the shared contract, the
 * {@code editor.*} keys (including the reasons of disabled actions) used in the sources, and the parameters of the
 * violation texts match the contract.
 */
class MessageCoverageTest {

    private static final Pattern KEY = Pattern.compile("\"(editor\\.[A-Za-z0-9_.]*[A-Za-z0-9_])\"(\\s*\\+)?");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final Pattern CODE_ENTRY = Pattern.compile("^\\s*\"([a-z0-9_.]+)\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL
            | Pattern.MULTILINE);

    private final ResourceBundle uk = Messages.bundle(Messages.UK);
    private final ResourceBundle en = Messages.bundle(Messages.EN);

    private static Path fixture() {
        String configured = System.getProperty("electrical.fixtures.dir");
        Path base = configured != null ? Path.of(configured) : Path.of("..", "..", "shared", "fixtures");
        return base.resolve("violation-codes.json");
    }

    /** code -> parameter names, read from the shared fixture (no JSON library needed for this flat shape). */
    private static Map<String, List<String>> codes() throws IOException {
        String json = Files.readString(fixture());
        Map<String, List<String>> codes = new TreeMap<>();
        Matcher m = CODE_ENTRY.matcher(json);
        while (m.find()) {
            List<String> params = new ArrayList<>();
            Matcher p = Pattern.compile("\"(\\w+)\"").matcher(m.group(2));
            while (p.find()) {
                params.add(p.group(1));
            }
            codes.put(m.group(1), params);
        }
        return codes;
    }

    private static TreeSet<String> placeholders(String text) {
        TreeSet<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    void theSharedCodeFileIsReadable() throws IOException {
        assertThat(codes()).containsKeys("name.too_long", "row.overlap", "value.out_of_range")
                .hasSizeGreaterThan(60);
        assertThat(codes().get("value.out_of_range")).containsExactlyInAnyOrder("max", "min");
        assertThat(codes().get("name.blank")).isEmpty();
    }

    @Test
    void everyViolationCodeHasATextInBothLanguages() throws IOException {
        for (String code : codes().keySet()) {
            assertThat(uk.containsKey("violations." + code)).as("uk violations." + code).isTrue();
            assertThat(en.containsKey("violations." + code)).as("en violations." + code).isTrue();
        }
    }

    @Test
    void violationTextsUseOnlyTheParametersOfTheirCode() throws IOException {
        for (Map.Entry<String, List<String>> code : codes().entrySet()) {
            for (ResourceBundle bundle : List.of(uk, en)) {
                String key = "violations." + code.getKey();
                if (bundle.containsKey(key)) {
                    assertThat(code.getValue()).as(key + " placeholders are parameters of the code")
                            .containsAll(placeholders(bundle.getString(key)));
                }
            }
        }
    }

    @Test
    void theGenericTextForAnUnknownCodeExistsInBothLanguagesWithTheCodePlaceholder() {
        for (ResourceBundle bundle : List.of(uk, en)) {
            assertThat(bundle.containsKey("violations.unknown")).isTrue();
            assertThat(placeholders(bundle.getString("violations.unknown"))).containsExactly("code");
        }
    }

    @Test
    void everyEditorKeyUsedInTheSourcesHasATextInBothLanguages() throws IOException {
        List<String> used = new ArrayList<>();
        for (Path root : List.of(Path.of("src", "main", "java"), Path.of("..", "core", "src", "main", "java"))) {
            try (Stream<Path> files = Files.walk(root)) {
                // SettingsFile names a properties key ("editor.translucent"), not a message
                for (Path file : files.filter(f -> f.toString().endsWith(".java"))
                        .filter(f -> !f.getFileName().toString().equals("SettingsFile.java")).toList()) {
                    Matcher m = KEY.matcher(Files.readString(file));
                    while (m.find()) {
                        // a literal followed by "+" is the start of a computed key: its parts are covered by the UI tests
                        if (m.group(2) == null) {
                            used.add(m.group(1));
                        }
                    }
                }
            }
        }

        assertThat(used).as("the scan finds the keys of the editor").hasSizeGreaterThan(50).contains("editor.reason.noRoom");
        for (String key : new TreeSet<>(used)) {
            assertThat(uk.containsKey(key)).as("uk " + key).isTrue();
            assertThat(en.containsKey(key)).as("en " + key).isTrue();
        }
    }

    @Test
    void everyDisabledReasonTextIsNotBlankInBothLanguages() {
        List<String> reasons = uk.keySet().stream().filter(k -> k.startsWith("editor.reason.")).toList();

        assertThat(reasons).isNotEmpty();
        for (String key : reasons) {
            assertThat(uk.getString(key)).as("uk " + key).isNotBlank();
            assertThat(en.getString(key)).as("en " + key).isNotBlank();
            assertThat(placeholders(en.getString(key))).as(key).isEqualTo(placeholders(uk.getString(key)));
        }
    }

    @Test
    void aMissingKeyIsNeverMistakenForATextInEitherLanguage() {
        Messages messages = new Messages();
        assertThat(messages.get("editor.reason.noSuchReason")).isEqualTo("!editor.reason.noSuchReason!");
        messages.setLocale(Messages.EN);
        assertThat(messages.get("editor.reason.noSuchReason")).isEqualTo("!editor.reason.noSuchReason!");
    }
}
