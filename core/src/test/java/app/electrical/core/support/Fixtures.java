package app.electrical.core.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Read-only access to the shared fixtures directory ({@code electrical.fixtures.dir}). */
public final class Fixtures {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Fixtures() {
    }

    public static Path dir() {
        String dir = System.getProperty("electrical.fixtures.dir");
        if (dir == null) {
            throw new IllegalStateException("System property electrical.fixtures.dir is not set");
        }
        return Path.of(dir);
    }

    public static JsonNode json(String file) {
        try {
            return MAPPER.readTree(Files.readString(dir().resolve(file)));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read fixture " + file, e);
        }
    }
}
