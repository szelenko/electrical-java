package app.electrical.core.storage;

/** Why a panel file could not be loaded. */
public enum UnreadableReason {
    /** {@code formatVersion} is greater than this build reads: the file was created by a newer version. */
    NEWER_VERSION,
    /** {@code formatVersion} is missing, invalid or older than any version this build reads. */
    UNSUPPORTED_VERSION,
    /** Malformed JSON or a structure that does not match the format. */
    INVALID_FORMAT,
    /** The panel id inside the file differs from the file name ({@code <id>.json}). */
    ID_MISMATCH,
    /** The file is larger than {@link PanelStore#MAX_FILE_BYTES}. */
    TOO_LARGE,
    /** The file could not be read. */
    IO_ERROR
}
