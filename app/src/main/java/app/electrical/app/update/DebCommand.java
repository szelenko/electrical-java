package app.electrical.app.update;

import java.nio.file.Path;
import java.util.regex.Pattern;

/** The shell command that installs a downloaded package (the fallback when the desktop has no package installer). */
public final class DebCommand {

    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_/.+:@%-]+");

    private DebCommand() {
    }

    /** {@code sudo apt install <path>}, the path quoted for a POSIX shell when it needs it. */
    public static String install(Path debFile) {
        String path = debFile.toAbsolutePath().toString();
        return "sudo apt install " + (SAFE.matcher(path).matches() ? path : "'" + path.replace("'", "'\\''") + "'");
    }
}
