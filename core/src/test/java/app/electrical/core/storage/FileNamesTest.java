package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FileNamesTest {

    // ---- success ----

    @Test
    void anOrdinaryNameIsKeptIncludingSpacesAndUnicode() {
        assertThat(FileNames.sanitise("Щит 1")).isEqualTo("Щит 1");
        assertThat(FileNames.sanitise("Tableau électrique №2 (ä, ö, ü)")).isEqualTo("Tableau électrique №2 (ä, ö, ü)");
        assertThat(FileNames.sanitise("日本語のパネル")).isEqualTo("日本語のパネル");
        assertThat(FileNames.sanitise("a.b.c")).isEqualTo("a.b.c");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "\\", ":", "*", "?", "\"", "<", ">", "|", "%", "\t", "\n", "\u0000", "\u001f", "\u007f"})
    void everyUnsafeCharacterBecomesAnUnderscore(String unsafe) {
        assertThat(FileNames.sanitise("a" + unsafe + "b")).isEqualTo("a_b");
    }

    @Test
    void pathSeparatorsCanNeverEscapeTheDirectory() {
        assertThat(FileNames.sanitise("../../etc/passwd")).isEqualTo(".._.._etc_passwd");
        assertThat(FileNames.sanitise("..\\..\\windows")).isEqualTo(".._.._windows");
        assertThat(FileNames.sanitise("C:\\x")).isEqualTo("C__x");
    }

    @Test
    void leadingSpacesAndTrailingDotsAndSpacesAreCut() {
        assertThat(FileNames.sanitise("   name")).isEqualTo("name");
        assertThat(FileNames.sanitise("name. . .")).isEqualTo("name");
        assertThat(FileNames.sanitise("name   ")).isEqualTo("name");
        assertThat(FileNames.sanitise("a b ")).isEqualTo("a b");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CON", "con", "Prn", "AUX", "NUL", "COM1", "com9", "LPT1", "lpt9"})
    void aWindowsDeviceNameGetsAPrefix(String reserved) {
        assertThat(FileNames.sanitise(reserved)).isEqualTo("_" + reserved);
    }

    @Test
    void aWindowsDeviceNameIsRecognisedBeforeTheFirstDotAndAfterCleaning() {
        assertThat(FileNames.sanitise("CON.txt")).isEqualTo("_CON.txt");
        assertThat(FileNames.sanitise("nul.tar.gz")).isEqualTo("_nul.tar.gz");
        assertThat(FileNames.sanitise("nul  ")).isEqualTo("_nul");
        assertThat(FileNames.sanitise("CON .txt")).isEqualTo("_CON .txt");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONSOLE", "CON1", "COM0", "COM10", "LPT0", "NULL", "xCON", "my CON"})
    void aNameThatOnlyLooksLikeADeviceNameIsKept(String name) {
        assertThat(FileNames.sanitise(name)).isEqualTo(name);
    }

    @Test
    void theResultIsAtMost200Utf8BytesAndNeverCutInsideACharacter() {
        String ascii = FileNames.sanitise("a".repeat(500));
        assertThat(ascii).hasSize(200);

        String cyrillic = FileNames.sanitise("ж".repeat(500));
        assertThat(cyrillic.getBytes(StandardCharsets.UTF_8)).hasSize(200);
        assertThat(cyrillic).isEqualTo("ж".repeat(100));

        String emoji = FileNames.sanitise("😀".repeat(100));
        assertThat(emoji).isEqualTo("😀".repeat(50));
        assertThat(emoji.getBytes(StandardCharsets.UTF_8)).hasSize(200);

        String odd = FileNames.sanitise("a" + "ж".repeat(200));
        assertThat(odd.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(200);
        assertThat(odd).doesNotContain("\uFFFD").matches("a(ж)+");
        assertThat(odd.getBytes(StandardCharsets.UTF_8)).hasSize(199);
    }

    @Test
    void aNameOfExactly200BytesIsKeptWhole() {
        assertThat(FileNames.sanitise("a".repeat(200))).hasSize(200);
        assertThat(FileNames.sanitise("a".repeat(201))).hasSize(200);
    }

    @Test
    void trailingSpacesLeftByTheLengthCutAreCutToo() {
        String name = "a".repeat(199) + " b";

        assertThat(FileNames.sanitise(name)).isEqualTo("a".repeat(199));
    }

    @Test
    void theResultIsStable() {
        List<String> inputs = List.of("Щит 1", "CON", "a/b:c", "  x. ", "ж".repeat(300), "😀".repeat(70), "nul.txt", "", "..");

        for (String input : inputs) {
            String once = FileNames.sanitise(input);
            assertThat(FileNames.sanitise(once)).as(input).isEqualTo(once);
        }
    }

    // ---- error / degenerate inputs ----

    @ParameterizedTest
    @CsvSource(value = {"''", "' '", "'...'", "' . . '", "'..'", "'   .   '"})
    void aNameWithNothingUsableFallsBackToPanel(String text) {
        assertThat(FileNames.sanitise(text)).isEqualTo("panel");
    }

    @Test
    void aNameOfOnlyUnsafeCharactersIsUnderscoresNotEmpty() {
        assertThat(FileNames.sanitise("///")).isEqualTo("___");
        assertThat(FileNames.sanitise("?")).isEqualTo("_");
    }

    @Test
    void theResultNeverEndsWithADotOrSpaceNorContainsASeparator() {
        for (String input : List.of("x.", "x ", "x. ", "x/", "a\\b", "ab" + " ".repeat(300), "a" + ".".repeat(250))) {
            String result = FileNames.sanitise(input);
            assertThat(result).as(input).isNotEmpty().doesNotEndWith(".").doesNotEndWith(" ")
                    .doesNotContain("/").doesNotContain("\\");
        }
    }
}
