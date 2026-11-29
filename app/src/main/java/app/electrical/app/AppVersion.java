package app.electrical.app;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** The application version and short git commit, from the resource generated at build time (empty when absent). */
record AppVersion(String version, String commit) {

    private static final String RESOURCE = "version.properties";

    private static final AppVersion CURRENT = read();

    /** The version of this build, read once. */
    static AppVersion load() {
        return CURRENT;
    }

    private static AppVersion read() {
        Properties properties = new Properties();
        try (InputStream in = AppVersion.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException e) {
            // the version line is informational: show what could be read
        }
        return new AppVersion(properties.getProperty("version", "").trim(), properties.getProperty("commit", "").trim());
    }
}
