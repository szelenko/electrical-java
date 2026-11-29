package app.electrical.core.validation;

import java.util.Map;
import java.util.Objects;

/**
 * A validation violation: a property path ({@code content.rails[2].elements[0].widthModules}, {@code name}),
 * a stable code and its parameters (names per {@code shared/fixtures/violation-codes.json}). Parameter values
 * are {@link Integer} for integer ranges and counts, {@link Double} for decimal ranges and {@link String}
 * otherwise.
 */
public record Violation(String path, String code, Map<String, Object> params) {

    public Violation {
        Objects.requireNonNull(path);
        Objects.requireNonNull(code);
        params = Map.copyOf(params);
    }
}
