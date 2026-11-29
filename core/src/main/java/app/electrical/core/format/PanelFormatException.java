package app.electrical.core.format;

/**
 * A panel file could not be read: malformed JSON, an unsupported or newer {@code formatVersion} or a wrong
 * structure.
 */
public final class PanelFormatException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Why reading failed. */
    public enum Kind {
        /** Not valid JSON (or trailing data, duplicate keys). */
        MALFORMED_JSON,
        /** {@code formatVersion} is missing, not an integer or older than any version this build reads. */
        UNSUPPORTED_VERSION,
        /** {@code formatVersion} is greater than this build's: the file was created by a newer version. */
        NEWER_VERSION,
        /**
         * Valid JSON of the supported version with a missing field, an unknown property, a wrong type, a number
         * that is not an integer in range, an unpaired surrogate or an unknown enum value.
         */
        INVALID_STRUCTURE
    }

    private final Kind kind;

    public PanelFormatException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public PanelFormatException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
