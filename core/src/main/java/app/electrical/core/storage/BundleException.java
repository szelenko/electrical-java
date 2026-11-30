package app.electrical.core.storage;

/** A zip bundle as a whole cannot be imported; {@link #reason()} says why (the app localises it). */
public final class BundleException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Why the archive is refused. */
    public enum Reason {
        /** The archive file is larger than {@link PanelBundle#MAX_ARCHIVE_BYTES}. */
        ARCHIVE_TOO_LARGE,
        /** More than {@link PanelBundle#MAX_JSON_ENTRIES} {@code .json} entries. */
        TOO_MANY_ENTRIES,
        /** A {@code .json} entry is larger than {@link PanelBundle#MAX_ENTRY_BYTES} uncompressed. */
        ENTRY_TOO_LARGE,
        /** The uncompressed data exceeds {@link PanelBundle#MAX_TOTAL_BYTES}. */
        TOTAL_TOO_LARGE,
        /** Not a readable zip archive. */
        INVALID_ARCHIVE,
        /** The archive holds no importable {@code .json} entry. */
        EMPTY_ARCHIVE
    }

    private final Reason reason;

    BundleException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
