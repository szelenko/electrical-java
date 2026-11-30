package app.electrical.app.update;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Starts other programs for the update (not unit-testable: it launches processes). Every started program gets no input
 * and its output discarded, so it never blocks on a pipe nobody reads and outlives this process cleanly.
 */
final class SystemActions {

    /** Seconds {@code xdg-open} gets to hand the package to the installer (it returns once the handler is started). */
    private static final int OPEN_WAIT_SECONDS = 10;
    private static final String RELAUNCH_SCRIPT =
            "n=0; while kill -0 \"$2\" 2>/dev/null && [ \"$n\" -lt 150 ]; do n=$((n+1)); sleep 0.2; done; exec \"$1\"";

    private SystemActions() {
    }

    private static ProcessBuilder quiet(ProcessBuilder builder) {
        boolean windows = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("windows");
        return builder.redirectInput(ProcessBuilder.Redirect.from(new File(windows ? "NUL" : "/dev/null")))
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
    }

    /** Starts the Windows setup (it waits for this application to close and offers to start it again at the end). */
    static void startWindowsSetup(Path setup) throws IOException {
        quiet(new ProcessBuilder(setup.toString()).directory(setup.getParent().toFile())).start();
    }

    /**
     * Opens the package with the desktop's default handler (the system package installer).
     *
     * @return whether the handler was started ({@code xdg-open} exited with 0 within the wait)
     */
    static boolean openPackage(Path debFile) throws IOException {
        Process process = quiet(new ProcessBuilder("xdg-open", debFile.toString())).start();
        try {
            if (!process.waitFor(OPEN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                process.destroy();
                return false;
            }
            return process.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Starts the AppImage again once this process has ended (it waits for the process id, at most 30 s, so the storage
     * lock is released before the new instance opens the data directory).
     */
    static void relaunchAppImage(Path appImage) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(List.of("sh", "-c", RELAUNCH_SCRIPT, "sh", appImage.toString(),
                Long.toString(ProcessHandle.current().pid())));
        // the variables of the old mount must not leak into the new instance
        builder.environment().keySet().removeAll(List.of("APPIMAGE", "APPDIR", "ARGV0", "OWD"));
        quiet(builder).start();
    }
}
