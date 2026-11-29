package app.electrical.core.storage;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/**
 * Where the panel files live: the system property {@value #PROPERTY} when set, otherwise the user data
 * directory of the operating system ({@code $XDG_DATA_HOME/electrical} or {@code ~/.local/share/electrical};
 * {@code %APPDATA%\Electrical}; {@code ~/Library/Application Support/Electrical}). Fails with
 * {@link IllegalStateException} when a home directory is needed and unknown.
 */
public final class DataDirectory {

    public static final String PROPERTY = "electrical.data.dir";

    private DataDirectory() {
    }

    /** The directory for this process. */
    public static Path resolve() {
        return resolve(Map.of(
                PROPERTY, orEmpty(System.getProperty(PROPERTY)),
                "os.name", orEmpty(System.getProperty("os.name")),
                "user.home", orEmpty(System.getProperty("user.home"))), System.getenv());
    }

    /** The directory for the given system properties ({@value #PROPERTY}, os.name, user.home) and environment. */
    public static Path resolve(Map<String, String> properties, Map<String, String> environment) {
        String override = properties.getOrDefault(PROPERTY, "").strip();
        if (!override.isEmpty()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        String os = properties.getOrDefault("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String appData = environment.getOrDefault("APPDATA", "");
            Path base = appData.isBlank() ? home(properties).resolve("AppData").resolve("Roaming") : Path.of(appData);
            return base.resolve("Electrical");
        }
        if (os.contains("mac")) {
            return home(properties).resolve("Library").resolve("Application Support").resolve("Electrical");
        }
        String xdg = environment.getOrDefault("XDG_DATA_HOME", "");
        // the XDG spec: a relative value is invalid and must be ignored
        Path base = !xdg.isBlank() && Path.of(xdg).isAbsolute()
                ? Path.of(xdg) : home(properties).resolve(".local").resolve("share");
        return base.resolve("electrical");
    }

    /** The user's home; an empty value is an error (never the working directory). */
    private static Path home(Map<String, String> properties) {
        String home = properties.getOrDefault("user.home", "").strip();
        if (home.isEmpty()) {
            throw new IllegalStateException("The user home directory is not known");
        }
        return Path.of(home);
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
