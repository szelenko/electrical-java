package app.electrical.core.storage;

import app.electrical.core.validation.Violation;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** A storage operation was refused or failed; {@link #kind()} says why. Never thrown for invalid user data otherwise. */
public final class PanelStoreException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Why the operation failed. */
    public enum Kind {
        /** Another panel that is not in the trash already has this name (trimmed, case-insensitive). */
        NAME_CONFLICT,
        /** No panel with this id. */
        NOT_FOUND,
        /** The operation needs an active panel, this one is in the trash. */
        IN_TRASH,
        /** The operation needs a panel in the trash, this one is active. */
        NOT_IN_TRASH,
        /** The name or the content has violations; see {@link #violations()}. */
        INVALID,
        /** The panel file cannot be loaded; see {@link #reason()}. */
        UNREADABLE,
        /** An I/O error. */
        IO
    }

    private final Kind kind;
    private final transient List<Violation> violations;
    private final UnreadableReason reason;

    private PanelStoreException(Kind kind, String message, List<Violation> violations, UnreadableReason reason,
                                Throwable cause) {
        super(message, cause);
        this.kind = Objects.requireNonNull(kind);
        this.violations = List.copyOf(violations);
        this.reason = reason;
    }

    static PanelStoreException of(Kind kind, String message) {
        return new PanelStoreException(kind, message, List.of(), null, null);
    }

    static PanelStoreException invalid(List<Violation> violations) {
        return new PanelStoreException(Kind.INVALID, "The panel has " + violations.size() + " violation(s).",
                violations, null, null);
    }

    static PanelStoreException unreadable(UnreadableReason reason, String message, Throwable cause) {
        return new PanelStoreException(Kind.UNREADABLE, message, List.of(), reason, cause);
    }

    static PanelStoreException io(String message, Throwable cause) {
        return new PanelStoreException(Kind.IO, message, List.of(), null, cause);
    }

    public Kind kind() {
        return kind;
    }

    /** The violations of an {@link Kind#INVALID} failure, empty otherwise. */
    public List<Violation> violations() {
        return violations;
    }

    /** The reason of an {@link Kind#UNREADABLE} failure, empty otherwise. */
    public Optional<UnreadableReason> reason() {
        return Optional.ofNullable(reason);
    }
}
