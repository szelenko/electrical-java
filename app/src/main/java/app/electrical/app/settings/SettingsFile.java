package app.electrical.app.settings;

import app.electrical.app.i18n.Messages;
import app.electrical.core.storage.AtomicFiles;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/** The settings file ({@code settings.properties} in the data directory); written atomically (temp file + move). */
public final class SettingsFile {

    public static final String NAME = "settings.properties";

    private static final String TEMP_PREFIX = "settings.";
    private static final String TEMP_SUFFIX = ".tmp";
    private static final String MODE = "theme.mode";
    private static final String PALETTE = "theme.palette";
    private static final String LANGUAGE = "language";
    private static final String PHASES = "addElement.phases";
    private static final String TRANSLUCENT = "editor.translucent";
    private static final String ADD_WIDTH = "addElement.width";
    private static final String ADD_HEIGHT = "addElement.height";
    private static final String AUTO_CHECK = "updates.autoCheck";
    private static final String LAST_CHECK = "updates.lastCheck";
    private static final String LAST_RUN_VERSION = "app.lastRunVersion";

    private final Path file;

    /** {@code directory == null} (the data directory is unknown): nothing is read or saved, the defaults apply. */
    public SettingsFile(Path directory) {
        this.file = directory == null ? null : directory.resolve(NAME);
    }

    /** The stored settings; a missing, unreadable or partly invalid file yields the defaults for what is wrong. */
    public AppSettings load() {
        if (file == null) {
            return AppSettings.DEFAULT;
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException e) {
            return AppSettings.DEFAULT;
        }
        AppSettings defaults = AppSettings.DEFAULT;
        ThemeMode mode = parse(ThemeMode.class, properties.getProperty(MODE), defaults.theme().mode());
        ThemePalette palette = parse(ThemePalette.class, properties.getProperty(PALETTE), defaults.theme().palette());
        Locale language = Messages.SUPPORTED.stream()
                .filter(l -> l.getLanguage().equals(properties.getProperty(LANGUAGE)))
                .findFirst().orElse(defaults.language());
        return new AppSettings(new ThemeChoice(mode, palette), language, parseInt(properties.getProperty(PHASES), 1),
                Boolean.parseBoolean(properties.getProperty(TRANSLUCENT)),
                new WindowSize(parseInt(properties.getProperty(ADD_WIDTH), 0), parseInt(properties.getProperty(ADD_HEIGHT), 0)),
                !"false".equals(properties.getProperty(AUTO_CHECK)), parseLong(properties.getProperty(LAST_CHECK), 0),
                properties.getProperty(LAST_RUN_VERSION, ""));
    }

    public void save(AppSettings settings) throws IOException {
        if (file == null) {
            return;
        }
        Properties properties = new Properties();
        properties.setProperty(MODE, settings.theme().mode().name());
        properties.setProperty(PALETTE, settings.theme().palette().name());
        properties.setProperty(LANGUAGE, settings.language().getLanguage());
        properties.setProperty(PHASES, Integer.toString(settings.addElementPhases()));
        properties.setProperty(TRANSLUCENT, Boolean.toString(settings.translucent()));
        properties.setProperty(AUTO_CHECK, Boolean.toString(settings.autoUpdateCheck()));
        properties.setProperty(LAST_CHECK, Long.toString(settings.lastUpdateCheck()));
        properties.setProperty(LAST_RUN_VERSION, settings.lastRunVersion());
        if (settings.addElementSize().isSet()) {
            properties.setProperty(ADD_WIDTH, Integer.toString(settings.addElementSize().width()));
            properties.setProperty(ADD_HEIGHT, Integer.toString(settings.addElementSize().height()));
        }
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        removeStaleTempFiles(directory);
        StringWriter text = new StringWriter();
        properties.store(text, null);
        AtomicFiles.write(file, TEMP_PREFIX, TEMP_SUFFIX, text.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Temp files that a crash left behind in an earlier session. */
    private static void removeStaleTempFiles(Path directory) throws IOException {
        try (DirectoryStream<Path> stale = Files.newDirectoryStream(directory, TEMP_PREFIX + "*" + TEMP_SUFFIX)) {
            for (Path temp : stale) {
                Files.deleteIfExists(temp);
            }
        }
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, E fallback) {
        if (value != null) {
            for (E constant : type.getEnumConstants()) {
                if (constant.name().equals(value)) {
                    return constant;
                }
            }
        }
        return fallback;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return value == null ? fallback : Long.parseLong(value.strip());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
