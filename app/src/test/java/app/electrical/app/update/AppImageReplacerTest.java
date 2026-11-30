package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppImageReplacerTest {

    @TempDir
    Path dir;

    @Test
    void theTargetGetsTheNewContentAndIsExecutable() throws IOException {
        Path target = dir.resolve("Electrical.AppImage");
        Files.writeString(target, "old");
        Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rw-r--r--"));
        Path downloaded = dir.resolve("new.AppImage");
        Files.write(downloaded, "new-bytes".getBytes(StandardCharsets.UTF_8));

        AppImageReplacer.replace(downloaded, target);

        assertThat(target).hasContent("new-bytes");
        assertThat(Files.getPosixFilePermissions(target)).contains(PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE);
        assertThat(dir.resolve("Electrical.AppImage.update")).doesNotExist();
        assertThat(downloaded).exists();
    }

    @Test
    void aTargetThatDoesNotExistYetIsCreated() throws IOException {
        Path downloaded = dir.resolve("new");
        Files.writeString(downloaded, "x");
        Path target = dir.resolve("fresh.AppImage");

        AppImageReplacer.replace(downloaded, target);

        assertThat(target).hasContent("x");
    }

    @Test
    void aMissingDownloadFailsAndLeavesTheOldFileAndNoStagedFile() throws IOException {
        Path target = dir.resolve("Electrical.AppImage");
        Files.writeString(target, "old");

        assertThatThrownBy(() -> AppImageReplacer.replace(dir.resolve("gone"), target)).isInstanceOf(NoSuchFileException.class);

        assertThat(target).hasContent("old");
        assertThat(dir.resolve("Electrical.AppImage.update")).doesNotExist();
    }
}
