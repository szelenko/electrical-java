package app.electrical.app.update;

import java.io.IOException;

/** A failure of the update that the user is told about in words (the kind selects the text). */
public final class UpdateException extends IOException {

    /** What went wrong. */
    public enum Kind {
        /** The release has no file for this installation. */
        NO_ASSET,
        /** {@code SHA256SUMS.txt} is missing or does not list the file. */
        NO_CHECKSUM,
        /** The downloaded file does not match its checksum. */
        CHECKSUM_MISMATCH,
        /** The user cancelled. */
        CANCELLED,
        /** The server answered something unusable. */
        BAD_RESPONSE,
        /** GitHub refused the request because of its rate limit (HTTP 403 / 429). */
        RATE_LIMITED,
        /** The server did not answer in time. */
        TIMEOUT
    }

    private final Kind kind;

    public UpdateException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
