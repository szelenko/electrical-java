package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DataDirectoryTest {

    private static Map<String, String> props(String os, String home) {
        return Map.of("os.name", os, "user.home", home);
    }

    @Test
    void theSystemPropertyOverridesEverything() {
        Map<String, String> properties = Map.of(DataDirectory.PROPERTY, "/tmp/x/../custom", "os.name", "Linux",
                "user.home", "/home/u");

        assertThat(DataDirectory.resolve(properties, Map.of("XDG_DATA_HOME", "/xdg")))
                .isEqualTo(Path.of("/tmp/custom"));
    }

    @Test
    void aBlankOverrideIsIgnored() {
        Map<String, String> properties = Map.of(DataDirectory.PROPERTY, "  ", "os.name", "Linux",
                "user.home", "/home/u");

        assertThat(DataDirectory.resolve(properties, Map.of())).isEqualTo(Path.of("/home/u/.local/share/electrical"));
    }

    @Test
    void linuxUsesXdgDataHomeWhenAbsolute() {
        assertThat(DataDirectory.resolve(props("Linux", "/home/u"), Map.of("XDG_DATA_HOME", "/data")))
                .isEqualTo(Path.of("/data/electrical"));
    }

    @Test
    void linuxFallsBackToTheHomeShareDirectory() {
        assertThat(DataDirectory.resolve(props("Linux", "/home/u"), Map.of()))
                .isEqualTo(Path.of("/home/u/.local/share/electrical"));
        assertThat(DataDirectory.resolve(props("Linux", "/home/u"), Map.of("XDG_DATA_HOME", "relative/dir")))
                .isEqualTo(Path.of("/home/u/.local/share/electrical"));
    }

    @Test
    void macUsesApplicationSupport() {
        assertThat(DataDirectory.resolve(props("Mac OS X", "/Users/u"), Map.of()))
                .isEqualTo(Path.of("/Users/u/Library/Application Support/Electrical"));
    }

    @Test
    void windowsUsesAppData() {
        assertThat(DataDirectory.resolve(props("Windows 11", "C:\\Users\\u"), Map.of("APPDATA", "/appdata")))
                .isEqualTo(Path.of("/appdata/Electrical"));
        assertThat(DataDirectory.resolve(props("Windows 11", "/h"), Map.of()))
                .isEqualTo(Path.of("/h/AppData/Roaming/Electrical"));
    }

    @Test
    void theProcessResolverHonoursTheSystemProperty() {
        String old = System.getProperty(DataDirectory.PROPERTY);
        try {
            System.setProperty(DataDirectory.PROPERTY, "/tmp/electrical-test-dir");
            assertThat(DataDirectory.resolve()).isEqualTo(Path.of("/tmp/electrical-test-dir"));
        } finally {
            if (old == null) {
                System.clearProperty(DataDirectory.PROPERTY);
            } else {
                System.setProperty(DataDirectory.PROPERTY, old);
            }
        }
    }
}
