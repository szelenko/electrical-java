package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AtomicFilesTest {

    @TempDir
    Path dir;

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private List<String> names() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    // ---- success ----

    @Test
    void writesANewFileAndLeavesNoTempFile() throws Exception {
        Path target = dir.resolve("a.json");

        AtomicFiles.write(target, "a.", ".json.tmp", bytes("hello"));

        assertThat(target).hasBinaryContent(bytes("hello"));
        assertThat(names()).containsExactly("a.json");
    }

    @Test
    void replacesAnExistingFileCompletely() throws Exception {
        Path target = dir.resolve("a.json");
        Files.writeString(target, "a much longer previous content");

        AtomicFiles.write(target, "a.", ".json.tmp", bytes("new"));

        assertThat(target).hasBinaryContent(bytes("new"));
        assertThat(names()).containsExactly("a.json");
    }

    @Test
    void writesEmptyAndLargeContentExactly() throws Exception {
        Path target = dir.resolve("a.json");
        byte[] large = new byte[3 * 1024 * 1024 + 7];
        for (int i = 0; i < large.length; i++) {
            large[i] = (byte) (i * 31);
        }

        AtomicFiles.write(target, "a.", ".json.tmp", large);
        assertThat(target).hasBinaryContent(large);
        AtomicFiles.write(target, "a.", ".json.tmp", new byte[0]);
        assertThat(target).hasBinaryContent(new byte[0]);
    }

    @Test
    void theTempFileLivesNextToTheTargetNotInTheSystemTempDirectory() throws Exception {
        Path sub = Files.createDirectory(dir.resolve("sub"));
        AtomicFiles.write(sub.resolve("x.json"), "x.", ".json.tmp", bytes("1"));

        assertThat(sub.resolve("x.json")).exists();
        assertThat(names()).containsExactly("sub");
    }

    @Test
    void aRelativeTargetIsResolvedAgainstTheWorkingDirectoryParent() throws Exception {
        // a target without a parent component must still work (the temp file goes to the absolute parent)
        Path relative = Path.of("atomic-files-test-" + System.nanoTime() + ".tmpout");
        try {
            AtomicFiles.write(relative, "t.", ".json.tmp", bytes("rel"));
            assertThat(relative).hasBinaryContent(bytes("rel"));
        } finally {
            Files.deleteIfExists(relative);
        }
    }

    // ---- error: the old target survives, the temp file is removed ----

    @Test
    void aMissingParentDirectoryFailsWithoutCreatingAnything() {
        Path target = dir.resolve("missing").resolve("a.json");

        assertThatThrownBy(() -> AtomicFiles.write(target, "a.", ".json.tmp", bytes("x"))).isInstanceOf(IOException.class);
        assertThat(dir.resolve("missing")).doesNotExist();
    }

    @Test
    void aFailingMoveRemovesTheTempFileAndKeepsWhatWasThere() throws Exception {
        // the target is a non-empty directory: the file cannot replace it, so the move fails after the temp file was written
        Path target = Files.createDirectory(dir.resolve("a.json"));
        Files.writeString(target.resolve("keep.txt"), "keep");

        assertThatThrownBy(() -> AtomicFiles.write(target, "a.", ".json.tmp", bytes("x"))).isInstanceOf(IOException.class);

        assertThat(names()).containsExactly("a.json");
        assertThat(target.resolve("keep.txt")).hasContent("keep");
    }

    @Test
    void aReadOnlyDirectoryFailsAndKeepsTheOldFile() throws Exception {
        Path target = dir.resolve("a.json");
        Files.writeString(target, "old");
        assumeTrue(dir.toFile().setWritable(false));
        try {
            assumeTrue(!Files.isWritable(dir), "directory permissions are not enforced (running as root?)");

            assertThatThrownBy(() -> AtomicFiles.write(target, "a.", ".json.tmp", bytes("new")))
                    .isInstanceOf(IOException.class);
        } finally {
            dir.toFile().setWritable(true);
        }

        assertThat(target).hasContent("old");
        assertThat(names()).containsExactly("a.json");
    }

    @Test
    void twoWritesToTheSameTargetUseDistinctTempFiles() throws Exception {
        Path target = dir.resolve("a.json");
        AtomicFiles.write(target, "a.", ".json.tmp", bytes("1"));
        AtomicFiles.write(target, "a.", ".json.tmp", bytes("2"));

        assertThat(target).hasBinaryContent(bytes("2"));
        assertThat(names()).containsExactly("a.json");
    }
}
