package app.electrical.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.electrical.app.i18n.Messages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The offline documentation: where it is, which page opens and the Linux copy of it. */
class DocumentationTest {

    private static final String MARKER = ".copied-from";

    @TempDir
    Path dir;

    private String docsDir;
    private String userHome;

    @BeforeEach
    void remember() {
        docsDir = System.getProperty(Documentation.DIRECTORY_PROPERTY);
        userHome = System.getProperty("user.home");
    }

    @AfterEach
    void restore() {
        restore(Documentation.DIRECTORY_PROPERTY, docsDir);
        restore("user.home", userHome);
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private static void file(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    // ---- index file ----

    @Test
    void ukrainianStartsAtTheRootOfTheSite() {
        assertThat(Documentation.indexFile(dir, Messages.UK)).isEqualTo(dir.resolve("index.html"));
    }

    @Test
    void englishStartsInItsOwnFolder() {
        assertThat(Documentation.indexFile(dir, Messages.EN)).isEqualTo(dir.resolve("en").resolve("index.html"));
    }

    @Test
    void anyOtherLanguageUsesAFolderNamedAfterIt() {
        assertThat(Documentation.indexFile(dir, Locale.GERMAN)).isEqualTo(dir.resolve("de").resolve("index.html"));
    }

    // ---- directory ----

    @Test
    void theSystemPropertyOverridesTheDocumentationFolder() {
        System.setProperty(Documentation.DIRECTORY_PROPERTY, dir.toString());

        assertThat(Documentation.directory()).isEqualTo(dir);
    }

    @Test
    void withoutThePropertyTheFolderIsDocsInTheRuntime() {
        System.clearProperty(Documentation.DIRECTORY_PROPERTY);

        assertThat(Documentation.directory()).isEqualTo(Path.of(System.getProperty("java.home")).resolve("docs"));
    }

    @Test
    void aBlankPropertyIsIgnored() {
        System.setProperty(Documentation.DIRECTORY_PROPERTY, "   ");

        assertThat(Documentation.directory()).isEqualTo(Path.of(System.getProperty("java.home")).resolve("docs"));
    }

    // ---- copy directory ----

    @Test
    void theLinuxCopyLivesUnderElectricalDocsInTheHomeFolderByVersion() {
        System.setProperty("user.home", dir.toString());

        assertThat(Documentation.copyDirectory("1.2.3")).isEqualTo(dir.resolve("Electrical").resolve("docs").resolve("1.2.3"));
    }

    @Test
    void anUnknownVersionUsesTheUnknownFolderAndOddCharactersAreReplaced() {
        System.setProperty("user.home", dir.toString());

        assertThat(Documentation.copyDirectory("").getFileName().toString()).isEqualTo("unknown");
        assertThat(Documentation.copyDirectory("1.0/../x y").getFileName().toString()).isEqualTo("1.0_.._x_y");
    }

    // ---- ensureCopy ----

    private Path source() throws IOException {
        Path source = dir.resolve("source");
        file(source.resolve("index.html"), "uk");
        file(source.resolve("en").resolve("index.html"), "en");
        file(source.resolve("assets").resolve("a").resolve("x.css"), "css");
        return source;
    }

    private Path target() {
        return dir.resolve("home").resolve("docs").resolve("1.0");
    }

    @Test
    void theFirstCopyContainsTheWholeTreeAndTheMarker() throws IOException {
        Documentation.ensureCopy(source(), target(), "1.0:100");

        assertThat(target().resolve("index.html")).hasContent("uk");
        assertThat(target().resolve("en").resolve("index.html")).hasContent("en");
        assertThat(target().resolve("assets").resolve("a").resolve("x.css")).hasContent("css");
        assertThat(target().resolve(MARKER)).hasContent("1.0:100");
    }

    @Test
    void anUnchangedMarkerDoesNotCopyAgain() throws IOException {
        Path source = source();
        Documentation.ensureCopy(source, target(), "1.0:100");
        file(target().resolve("local-edit.txt"), "kept");
        file(source.resolve("new.html"), "new");

        Documentation.ensureCopy(source, target(), "1.0:100");

        assertThat(target().resolve("local-edit.txt")).exists();
        assertThat(target().resolve("new.html")).doesNotExist();
    }

    @Test
    void aChangedMarkerReplacesTheCopyWithTheNewSource() throws IOException {
        Path source = source();
        Documentation.ensureCopy(source, target(), "1.0:100");
        file(target().resolve("old-only.txt"), "stale");
        file(source.resolve("new.html"), "new");

        Documentation.ensureCopy(source, target(), "1.0:200");

        assertThat(target().resolve("old-only.txt")).doesNotExist();
        assertThat(target().resolve("new.html")).hasContent("new");
        assertThat(target().resolve(MARKER)).hasContent("1.0:200");
    }

    @Test
    void aCopyWithoutAMarkerIsAnIncompleteCopyAndIsRedone() throws IOException {
        Path source = source();
        file(target().resolve("half.txt"), "partial");

        Documentation.ensureCopy(source, target(), "1.0:100");

        assertThat(target().resolve("half.txt")).doesNotExist();
        assertThat(target().resolve("index.html")).exists();
    }

    @Test
    void foldersOfOtherVersionsAndLeftoverTempFoldersAreRemoved() throws IOException {
        Path root = target().getParent();
        file(root.resolve("0.9").resolve("index.html"), "old");
        file(root.resolve(".copy-abandoned").resolve("part.html"), "partial");
        file(root.resolve("notes.txt"), "a file, not a folder");

        Documentation.ensureCopy(source(), target(), "1.0:100");

        assertThat(root.resolve("0.9")).doesNotExist();
        assertThat(root.resolve(".copy-abandoned")).doesNotExist();
        assertThat(root.resolve("notes.txt")).exists();
        assertThat(target()).isDirectory();
    }

    @Test
    void otherFoldersAreRemovedAlsoWhenTheCopyIsAlreadyCurrent() throws IOException {
        Path root = target().getParent();
        Documentation.ensureCopy(source(), target(), "1.0:100");
        file(root.resolve("0.8").resolve("index.html"), "old");

        Documentation.ensureCopy(source(), target(), "1.0:100");

        assertThat(root.resolve("0.8")).doesNotExist();
    }

    @Test
    void noTempFolderRemainsAfterASuccessfulCopyOrReplacement() throws IOException {
        Documentation.ensureCopy(source(), target(), "1.0:100");
        Documentation.ensureCopy(source(), target(), "1.0:200");

        try (Stream<Path> names = Files.list(target().getParent())) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("1.0");
        }
    }

    @Test
    void aMissingSourceFailsAndKeepsTheExistingCopyUntouched() throws IOException {
        Documentation.ensureCopy(source(), target(), "1.0:100");

        assertThatThrownBy(() -> Documentation.ensureCopy(dir.resolve("no-such-source"), target(), "1.0:200"))
                .isInstanceOf(IOException.class);

        assertThat(target().resolve("index.html")).hasContent("uk");
        assertThat(target().resolve(MARKER)).hasContent("1.0:100");
        try (Stream<Path> names = Files.list(target().getParent())) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("1.0");
        }
    }
}
