package app.electrical.core.format;

import app.electrical.core.model.Coded;
import app.electrical.core.model.Text;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** A JSON node together with its path, with typed accessors that fail with a path-carrying message. */
final class JsonNodes {

    /** Unchecked carrier of a structure problem; converted to a {@link PanelFormatException} at the top. */
    static final class StructureException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        StructureException(String message) {
            super(message);
        }
    }

    private static final java.util.regex.Pattern INSTANT = java.util.regex.Pattern.compile(
            "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?Z");

    private final JsonNode json;
    private final String path;
    private final Set<String> read = new HashSet<>();

    JsonNodes(JsonNode json, String path) {
        this.json = json;
        this.path = path;
    }

    JsonNodes field(String name) {
        if (!json.isObject()) {
            throw fail("must be an object");
        }
        JsonNode child = json.get(name);
        if (child == null) {
            throw new StructureException(path + "." + name + ": missing");
        }
        read.add(name);
        return new JsonNodes(child, path + "." + name);
    }

    /**
     * Reads this node as an object with {@code reader} and then fails on every property the reader did not
     * ask for (the format has no unknown properties).
     */
    <T> T object(Function<JsonNodes, T> reader) {
        if (!json.isObject()) {
            throw fail("must be an object");
        }
        T result = reader.apply(this);
        for (var names = json.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            if (!read.contains(name)) {
                throw new StructureException(path + "." + name + ": unknown property");
            }
        }
        return result;
    }

    /** A JSON array of objects, each read with {@link #object}. */
    <T> List<T> objects(Function<JsonNodes, T> reader) {
        return list(item -> item.object(reader));
    }

    /** Whether this object has the property (an optional property; reading it with {@link #field} marks it read). */
    boolean has(String name) {
        return json.isObject() && json.has(name);
    }

    /** A UTC timestamp with whole-second precision, e.g. {@code 2026-11-29T10:15:30Z}. */
    Instant instant() {
        String text = anyString();
        // exactly the shape the web backend accepts (and this application always wrote): yyyy-MM-ddTHH:mm:ss, an optional
        // fraction of 1 to 9 digits (only an all-zero one passes the whole-second check below), then Z
        if (!INSTANT.matcher(text).matches()) {
            throw fail("must be an ISO-8601 UTC timestamp");
        }
        Instant instant;
        try {
            instant = Instant.parse(text);
        } catch (DateTimeParseException e) {
            throw fail("must be an ISO-8601 UTC timestamp");
        }
        if (instant.getNano() != 0) {
            throw fail("must have whole-second precision");
        }
        return instant;
    }

    boolean isNull() {
        return json.isNull();
    }

    /** A string without unpaired surrogates (it must be encodable as UTF-8). */
    String string() {
        String text = anyString();
        if (Text.hasUnpairedSurrogate(text)) {
            throw fail("must not contain an unpaired surrogate");
        }
        return text;
    }

    /** A string as it is; only the panel name uses this, the validator reports {@code name.invalid_encoding}. */
    String anyString() {
        if (!json.isTextual()) {
            throw fail("must be a string");
        }
        return json.textValue();
    }

    /** A JSON integer within the int range; decimals, exponents, non-finite and huge numbers are rejected. */
    int integer() {
        if (!json.isIntegralNumber() || !json.canConvertToInt()) {
            throw fail("must be an integer");
        }
        return json.intValue();
    }

    boolean bool() {
        if (!json.isBoolean()) {
            throw fail("must be a boolean");
        }
        return json.booleanValue();
    }

    <E extends Enum<E> & Coded> E code(Class<E> type) {
        String text = string();
        for (E constant : type.getEnumConstants()) {
            if (constant.code().equals(text)) {
                return constant;
            }
        }
        throw fail("unknown value \"" + text + "\"");
    }

    <T> List<T> list(Function<JsonNodes, T> element) {
        if (!json.isArray()) {
            throw fail("must be an array");
        }
        List<T> result = new ArrayList<>(json.size());
        for (int i = 0; i < json.size(); i++) {
            result.add(element.apply(new JsonNodes(json.get(i), path + "[" + i + "]")));
        }
        return result;
    }

    StructureException fail(String message) {
        return new StructureException(path + ": " + message);
    }
}
