package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class DebCommandTest {

    @Test
    void aPlainPathIsNotQuoted() {
        assertThat(DebCommand.install(Path.of("/tmp/electrical_1.2.3_amd64.deb")))
                .isEqualTo("sudo apt install /tmp/electrical_1.2.3_amd64.deb");
    }

    @Test
    void aPathWithASpaceIsQuoted() {
        assertThat(DebCommand.install(Path.of("/tmp/my dir/e.deb"))).isEqualTo("sudo apt install '/tmp/my dir/e.deb'");
    }

    @Test
    void aSingleQuoteInThePathIsEscaped() {
        assertThat(DebCommand.install(Path.of("/tmp/it's/e.deb"))).isEqualTo("sudo apt install '/tmp/it'\\''s/e.deb'");
    }

    @Test
    void shellMetacharactersAreNeverLeftBare() {
        for (String bad : new String[] {"/tmp/a;rm -rf x/e.deb", "/tmp/$(id)/e.deb", "/tmp/`id`/e.deb", "/tmp/a&b/e.deb",
                "/tmp/a|b/e.deb", "/tmp/a>b/e.deb", "/tmp/a\"b/e.deb", "/tmp/a*b/e.deb", "/tmp/a$HOME/e.deb", "/tmp/a\\b/e.deb"}) {
            String command = DebCommand.install(Path.of(bad));

            assertThat(command).as(bad).startsWith("sudo apt install '").endsWith("'");
        }
    }

    @Test
    void aRelativePathIsMadeAbsolute() {
        assertThat(DebCommand.install(Path.of("e.deb"))).startsWith("sudo apt install /").endsWith("/e.deb");
    }
}
