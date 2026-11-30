package app.electrical.app.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;

/** Replaces the running AppImage file by the downloaded one: written next to it, made executable, then moved over it atomically. */
public final class AppImageReplacer {

    private AppImageReplacer() {
    }

    /**
     * @param downloaded the verified new AppImage
     * @param target     the file the running AppImage was started from ({@code $APPIMAGE})
     */
    public static void replace(Path downloaded, Path target) throws IOException {
        Path staged = target.resolveSibling(target.getFileName() + ".update");
        try {
            Files.copy(downloaded, staged, StandardCopyOption.REPLACE_EXISTING);
            Files.setPosixFilePermissions(staged, PosixFilePermissions.fromString("rwxr-xr-x"));
            Durable.sync(staged);
            // a new inode: the running process keeps its mount of the old file
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
    }
}
